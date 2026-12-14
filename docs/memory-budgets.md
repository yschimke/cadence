# Android memory budgets

From Android 17 QPR2 (API 37.2), an app can declare soft memory budgets per process state.
Cadence's release builds declare them in `src/release/AndroidManifest.xml`, so debug builds run
without budgets. `benchmarkRelease` merges the release source set and does have them.

| App | Perceptible | Background | Foreground | Calibrated |
| --- | --- | --- | --- | --- |
| Phone (`composeApp`) | 128 MB | 96 MB | none | Yes, below |
| Phone `:notification_listener` process | 32 MB (process budget) | | | Checked: it uses about 3 MB |
| Watch (`wearApp`) | 64 MB | 48 MB | none | No: the Wear OS 7.1 image runs with the memory limiter off |

What the platform does with them:

- A `<memory-budget>` under `<application>` is the **package** budget: the app UID cgroup's
  `memory.high`. It covers every process of the app together. Only a clause under `<processes>`
  (AGP 9.5+), a runtime `setProcessBudgetBytes` or `am memory-limiter manual -p` sets a
  **process** budget.
- Budgets are soft. Going over makes the kernel reclaim: file pages are dropped and anonymous
  memory goes to swap. It costs refaults and CPU, and never kills. The Memory Limiter, a separate
  Android 17 mechanism, is what kills a runaway process; `CadenceMemory.reportRecentMemoryExits`
  reports those exits as `process_exit_memory`.
- With no `background` clause, the `perceptible` clause also applies in the background. Cadence
  declares both.
- Process states: the visible UI is foreground. `PodcastPlaybackService` (`mediaPlayback`),
  `SyncForegroundService` (`dataSync`) and WorkManager's foreground service for
  `PodcastPreparationWorker` are perceptible. Workers without a foreground service (including
  `OvernightPodcastWorker`, which Android doesn't allow one at 2:00), widget broadcasts,
  `PhoneWearCommandService` and the cached app are background.

## What CadenceMemory does

`shared/src/androidMain/kotlin/ee/schimke/cadence/CadenceMemory.kt`, installed from
`CadenceApplication.onCreate` in the main process. The only large rebuildable cache Cadence holds
is decoded podcast artwork in Coil's memory cache. Everything else is either small or on disk.

| Signal | What happens to Coil's memory cache |
| --- | --- |
| `TRIM_MEMORY_UI_HIDDEN` (20), `TRIM_MEMORY_RUNNING_LOW` (10) | Trimmed to half its size, so a brief app switch comes back to warm artwork |
| `TRIM_MEMORY_BACKGROUND` (40) and above, `TRIM_MEMORY_RUNNING_CRITICAL` (15), `onLowMemory` | Cleared |
| Last Activity stopped, and no `UI_HIDDEN` within 10 s | Cleared. Android doesn't send `UI_HIDDEN` while a foreground service keeps the process perceptible, so playback or a sync would otherwise keep the artwork all night |
| Package or process over budget (37.2+) | Cleared, at most once per 30 s (`OverBudgetReleaseGate`) |

- `MemoryBudgetManager` listeners are registered for **both** the package and the process
  budget, on their own `HandlerThread`. The manifest's clauses only ever reach the package
  listener.
- Newer images call back about once a second while the app stays over budget. Once the cache is
  empty, clearing it again only throws away what the next frames decoded, hence the gate.
- Every callback is reported, through `OverBudgetBackoff` (one per scope): the first of a burst at
  once, then windows doubling from 1 to 30 minutes, reset after 10 quiet minutes. Each window is
  a `memory_over_budget` analytics event (`scope`, `count`, `usage_mb`, `peak_usage_mb`,
  `budget_mb`, `window_s`) and one `CadenceMemory` logcat line.
- A process whose UI never started (a worker, a widget broadcast) has decoded no artwork, so
  `applyTrim` doesn't create the image loader just to empty it.
- `:notification_listener` returns from `onCreate` before any of this: it holds no cache.

The unit tests are in `composeApp/src/test/kotlin/ee/schimke/cadence/CadenceMemoryTest.kt`.

## Calibration, December 2026

Following the [budgets guide](https://developer.android.com/topic/performance/memory/app-memory-budgets):
find the knee, add 10–20 % headroom, and accept at most about 5 % more CPU and 15 % slower warm
resume.

Setup: the `android-38.0-beta1` emulator (Android 18 Beta 1, reports 37.2; 4 GB). It enforces the
background clause; the 37.2 rev 7 image doesn't. `benchmarkRelease` builds, one per candidate,
three interleaved runs each. The app subscribed to a real public podcast feed (three episodes,
55 minutes, about 55 MB of MP3), so the job downloads over the network and the UI shows real
artwork. Each run:

1. **Return from Home**: launch, scroll the Home screen, Home, 15 s in the background, then a warm
   resume.
2. **Download and prepare**: the prepared episodes deleted, *Download* tapped, Home, 45 s. The job
   runs as `PodcastPreparationWorker` under WorkManager's `dataSync` foreground service
   (perceptible), then the process drops to background when it finishes.
3. **Playback**: *Play on phone*, Home, 20 s (`PodcastPlaybackService`, perceptible).

Memory is the package (UID) cgroup: `memory.current`, `anon` from `memory.stat`,
`memory.swap.current`, `workingset_refault_*`, `memory.events` `high`, and `cpu.stat`. Medians of
three runs, with the range where it varied.

| Candidate (perceptible / background) | Home: memory after 15 s | Download: peak | Download: swap | Download: file refaults | Playback: `high` events |
| --- | --- | --- | --- | --- | --- |
| none | 42 MB | 151 MB | 0 | 330 | 0 |
| 128 / 48 | 41 MB | 115 MB | 8 MB (0–16) | 749 | 0 |
| 128 / 64 (shipped before) | 42 MB | 98 MB | 7 MB (0–15) | 21 | 0 |
| **128 / 80** | 42 MB | 92 MB | **0** (one later run: 2 MB) | 120 | 0 |
| 96 / 96 | 42 MB | 92 MB | 0 (0–10) | 3,162 (1,649–10,845) | 17 |
| 64 / 64 | 42 MB | 63 MB | 0 (0–10) | 17,618 (14,576–19,271) | 33 |

What it shows:

- Cadence's own memory is small. Anonymous memory peaks at 42–48 MB on Home and during the job,
  and at 51–61 MB during playback. In the background, after the trims, the app sits at about
  42 MB.
- The rest is page cache. The job writes each episode, then reads it back to prepare it. With no
  budget the package reaches 150–170 MB, and nothing needs it to.
- **Perceptible.** At 64 and 96 MB the preparation re-reads thousands of file pages that it has
  just written (17,600 and 3,200 median), and playback crosses the budget (`high` events). At
  128 MB the file refaults match the unbudgeted runs. 128 MB stays.
- **Background.** When the job's foreground service stops, the process becomes background with
  90–125 MB charged, mostly page cache. At 48 and 64 MB two of three runs swapped 7–16 MB of anon
  memory. At 80 MB, one of six runs (the three above and three more with the final build) swapped
  2 MB. On these flows the knee sits between 64 and 80 MB. The overnight job, below, moved the
  budget on to 96 MB.
- With the final build, each job's first package callback reached the app (`CadenceMemory: over
  package budget: 1x, usage 127 MB of 128 MB`) in the same millisecond as the platform's
  `onLimitExceeded`.
- CPU stayed within run-to-run noise (download job 2.5–3.3 s) for every candidate, and warm
  resume stayed at 31–52 ms. No run was killed.

### The overnight job

`OvernightPodcastWorker` runs at 2:00 while charging. It called `setForeground` from there, which
Android 12+ refuses from the background (`ForegroundServiceStartNotAllowedException`), so the job
failed every night. It no longer asks for one, and runs as an ordinary job. (Catching the refusal
isn't enough: WorkManager has already moved the worker to its foreground set by then, and ignores
JobScheduler's stop requests for it.) JobScheduler gives it about ten minutes, and a stopped
preparation resumes on the retry. It therefore runs under the
**background** budget, in a fresh process: it refreshes the feed (2 MB of XML for Up First), then
downloads and prepares.

Three interleaved runs each: WorkManager's database cleared, the clock moved to the next 02:05, the
job forced in a fresh process, measured for 75 s. Every run prepared all three episodes.

| Background budget | Peak | Anonymous peak | `high` events | Anon refaults | File refaults | CPU |
| --- | --- | --- | --- | --- | --- | --- |
| none | 135–136 MB | 51–78 MB | 0 | 0–1 | 0–59 | 2.5–8.3 s |
| 80 MB | 79 MB | 76 MB | 199–207 | 228–657 | 561–1,828 | 2.2–2.5 s |
| **96 MB** | 93–95 MB | 25–78 MB | 111–122 | **0–1** | 793–1,962 | 2.1–5.8 s |

The job holds up to 78 MB of anonymous memory, so at 80 MB the kernel had to swap some of it out
and read it back on every run. At 96 MB it only drops file pages, as at 128 MB. CPU didn't change.
The guide's 10–20 % headroom over 78 MB gives 86–94 MB, so the background budget goes from 80 to
**96 MB**.

### A bigger library

Planet Money at ten episodes: ten covers, 4 hours, 227 MB of MP3. Two interleaved runs each, with
the same flows as above.

| Budget | Home: anonymous in the foreground | Home: after 15 s | Download: peak | Download: time | Download: CPU | Download: file refaults |
| --- | --- | --- | --- | --- | --- | --- |
| none | 68–73 MB | 57–63 MB | 526–542 MB | 25–62 s | 9.9–31.7 s | 1,387–6,512 |
| 128 / 96 | 69–74 MB | 61–67 MB | 127 MB | 25–35 s | 9.4–9.9 s | 61,328–62,301 |

- Ten covers take Home from about 45 to 70 MB of anonymous memory. After Home it settles at
  57–67 MB, which 80 MB would barely cover and 96 MB does.
- Without a budget, the 227 MB job keeps every episode in page cache: 540 MB. At 128 MB it reads
  each episode back from storage after writing it (62,000 file refaults, about 240 MB), but it
  took no more time or CPU than the unbudgeted runs. Network speed decides how long it takes.

### `:notification_listener`

With notification access granted, `NowPlayingNotificationListener`'s process cgroup has
`memory.high` 32 MB (the process budget applies) and about 2.6 MB charged to it, all anonymous. Its
28 MB RSS is mostly shared zygote pages, which aren't charged to it. It never came near its
budget. Its memory also counts towards the package budget.

### Tried and dropped: hard links

Preparing an untouched episode copies it from `source/` to `audio/`, so the job writes it twice,
and both copies are charged as page cache. A hard link would avoid the copy, but Android doesn't
allow apps to create them (`avc: denied { link } ... untrusted_app ... app_data_file`). The copy
stays.

Caveats. One emulator and two feeds. The copy to the headphones over USB (`SyncForegroundService`)
wasn't run: the emulator has no SWIM PRO drive. It's file I/O like the download job, so measure it
on a device with the headset. The watch's budgets are still starting points.

## Repeating it

Use a `benchmarkRelease` build and `adb root`:

```sh
./gradlew :composeApp:assembleBenchmarkRelease
adb install -r -g composeApp/build/outputs/apk/benchmarkRelease/composeApp-benchmarkRelease.apk
PID=$(adb shell pidof ee.schimke.cadence)
CG=/sys/fs/cgroup$(adb shell "sed -n 's/^0:://p' /proc/$PID/cgroup")
UID_CG=${CG%/pid_*}          # the package budget lives here
adb shell "cat $UID_CG/memory.high $UID_CG/memory.current $UID_CG/memory.swap.current"
adb shell "grep -E '^(anon|workingset_refault_anon|workingset_refault_file) ' $UID_CG/memory.stat"
adb shell "cat $UID_CG/memory.events"
adb logcat -s CadenceMemory MemoryLimiter
```

- `memory.high` shows which budget applies at the moment: the limiter's own ceiling while
  visible (1,843 MB on a 4 GB emulator), then the perceptible or background clause.
- `MemoryLimiter: onLimitExceeded: pid=0 ... pkg=ee.schimke.cadence` is the package budget;
  `CadenceMemory: over package budget ...` is the app hearing about it.
- There is no shell getter for an app's budget, and `am memory-limiter manual` also sets
  `memory.max`, which can kill. Build one APK per candidate instead.
- WorkManager won't force-run periodic work before it is due. To run `OvernightPodcastWorker` on
  demand: stop the app and delete `no_backup/androidx.work.workdb*` (WorkManager's state, not the
  library), launch the app so it schedules the job, kill the process, turn automatic time off and
  move the clock to the next 02:05 with `adb shell cmd alarm set-time`. Wait 15 s for the network,
  then `adb shell cmd jobscheduler run -f -n androidx.work.systemjobscheduler ee.schimke.cadence
  <job id>` (the id is in `dumpsys jobscheduler ee.schimke.cadence`). Put the clock back after.
  Don't move it far ahead: with the clock 17 days ahead, the feed's TLS connection failed ("the
  secure connection failed").
- Don't `am force-stop` before forcing a job: it cancels the app's jobs.
- The app's last status line is in `shared_prefs/podcast-widget.xml` (`status`), readable as root.
