# Simulator scenarios: Cadence at the pool

These tests run the real debug APK in
[android-simulator](https://github.com/yschimke/android-simulator) (Robolectric on the JVM: no
phone, emulator or headphones) with the devices Cadence talks to played by the test: the OpenSwim
Pro over Bluetooth audio and its RFCOMM control channel, and its SWIM PRO drive over USB.

| File | What it is |
| --- | --- |
| `fixtures/pool.yaml` | A `--state` fixture: the OpenSwim Pro connected (A2DP/HFP, 70%, offering `0xFEF0`), the phone offline on 40% battery. |
| `fixtures/drive.yaml` | The same phone with the headphones plugged in by USB instead: the SWIM PRO drive mounted and no Bluetooth, as the real headset does it ([research/usb.md](../research/usb.md)). |
| `fixtures/pool-headset.yaml` | The pool, with `peers/openswim.py` answering the headset's control channel, for manual runs. |
| `peers/openswim.py` | The OpenSwim Pro's side of the `A5 5A` RFCOMM protocol: decodes what the app writes (checking each request's CRC-16/Modbus seed), acknowledges it, and records it; and the headset's power button, off and on. Used in-process by the tests, or as a simulator peer. |
| `support.py` | The shared launch: one simulator per test class, screenshots and the simulator log under `build/simulator/<scenario>/`. |
| `test_rfcomm.py` | A renamed headset is probed (a state query) and verified; switching to MP3 and choosing the Vocal EQ each round-trip; every socket opens, writes once and closes. |
| `test_pool.py` | At the pool, the headphones are shown, and go and come back as they are turned off and on. Plugged in, the drive is shown; adding a folder opens the picker on the drive and grants it; unplugging unmounts it. One known bug is an expected failure: the headphone battery level does not follow the headset. |
| `hosted/openswim.fixture.json`, `hosted/openswim.responders.json` | The pool as sim.coo.ee plays it, written by `hosted/generate.py` from `peers/openswim.py`: the headset connected and answering its control channel as declarative responders (no peer process runs there). See [Hosted sessions](#hosted-sessions-simcooee). |
| `fixtures/host.yaml` | The real OpenSwim Pro and SWIM PRO drive on a Linux host, passed through by android-simulator's host bridges. See [The real headset and drive](#the-real-headset-and-drive). |
| `test_host_passthrough.py` | The same bridges with the hardware stood in for: the headset's control channel is a TCP socket answering as `peers/openswim.py` does, and the drive is a directory in a fake sysfs. Probe, MP3 and Vocal EQ go through the bridge, which records each exchange both ways; the drive stays on the host until allowed, then is the headphones' storage at `/storage/1A2B-3C4D`, the picker grants it whole, and unplugging on the host unplugs the phone. Skipped on an android-simulator without `android_simulator.host`. |
| `test_integrations.py` | Each home-screen widget renders with the headset's state, episode preparation waits for charging, and the first launch asks for no permission. |

## Run

```bash
pip install "git+https://github.com/yschimke/android-simulator@v1.5.0#subdirectory=clients/python"
./gradlew :composeApp:assembleDebug
export ANDROID_HOME=...                      # an SDK with platforms/android-36
export COMPOSE_PREVIEW_SIMULATOR_JAVA=...    # a JDK 21+
export SIM_CLI=/path/to/android-simulator    # optional; else android-simulator on the PATH
python3 -m unittest discover -s simulator -p 'test_*.py' -v
```

`CADENCE_APK` points at another APK; `CADENCE_SIMULATOR_OUT` moves the report from
`build/simulator`. They need android-simulator 0.7.0 or newer: Bluetooth audio, USB storage,
RFCOMM and the Python client came in 0.6.0, the failure capture (`android_simulator.testing`)
in 0.7.0, and the host bridges `test_host_passthrough.py` uses (`android_simulator.host`) in 1.4.0;
CI runs 1.5.0.

A manual run with the headphones answering:

```bash
android-simulator composeApp/build/outputs/apk/debug/composeApp-debug.apk \
  --state simulator/fixtures/pool-headset.yaml --launcher
```

Turn on Settings → Headphone controls, then open Bluetooth controls on Home.

## The real headset and drive

On a Linux host with the headphones, `fixtures/host.yaml` passes them through to the simulated
phone instead of playing them:

- The **headset** must be paired with the host (`bluetoothctl pair A4:C1:38:00:5A:02`). Find the
  RFCOMM channel it offers `0xFEF0` on with `sdptool browse A4:C1:38:00:5A:02`. The bridge connects
  it on the phone and relays each of Cadence's control sockets to it over BlueZ. Every frame, both
  ways, goes to `build/simulator/openswim.jsonl`, one JSON line each: the record of what the real
  headset answers ([#824](https://github.com/yschimke/cadence/issues/824)). Its audio stays on the
  host.
- The **drive**: plug in the headphones with the cable and let the desktop mount SWIM PRO. While it
  is mounted, the phone has it as a USB device (Genesys Logic `05E3:0761`, the real serial) and a
  removable volume with the drive's FAT serial as its UUID. It is mounted at `/storage/<UUID>`, as
  on a phone, and backed by the host's mount point, so what Cadence copies lands on the real
  drive. Unmounting it on the host unplugs it from the phone. The real headset has no
  Bluetooth while it is plugged in, and stays off when unplugged until its power button is pressed
  ([research/usb.md](../research/usb.md)), so expect the headset and the drive one at a time.

Nothing on your machine reaches the simulator until you allow it, once, on that machine. A
fixture, this one included, can only ask:

```bash
python3 -m android_simulator.host.allow bluetooth A4:C1:38:00:5A:02
python3 -m android_simulator.host.allow usb 05E3:0761            # --serial <n>: only your pair's drive
```

`--list` shows what is allowed and `--revoke` takes a device off. A device the fixture asks for that
is not allowed stays on the host, and the simulator's log says how to allow it.

```bash
OPENSWIM_CHANNEL=<n> android-simulator composeApp/build/outputs/apk/debug/composeApp-debug.apk \
  --state simulator/fixtures/host.yaml --launcher
```

`python3 -m android_simulator.host.usb --list` shows the mounted drives the bridge can see. Another
headset: change its address in the fixture, in both places.

## Hosted sessions (sim.coo.ee)

[sim.coo.ee/simulator/cadence](https://sim.coo.ee/simulator/cadence) runs the releases, and
`sim-publish.yml` publishes a PR's build there. Without a device beside it, Cadence there shows
only onboarding. The hosted service runs no peer process, so the headset is played by its
**responders**: rules that match each RFCOMM write's command word (past the frame's length and
checksum, with `valueOffset`) and send `peers/openswim.py`'s acknowledgement. Every session, the
phone starts on 40% battery with the OpenSwim Pro connected, offering `0xFEF0`, and the Bluetooth
and notification permissions granted. Open Settings → Headphone controls, then Bluetooth controls
on Home: the probe verifies the headset, and MP3 mode, EQ presets, volume and the media keys each
round-trip. The SWIM PRO drive is not there: the service's fixtures don't attach USB devices.

After changing `peers/openswim.py` or `fixtures/pool.yaml`, regenerate and give the files to the
operator, who stores them as the `cadence` app's and the `yschimke/cadence` project's `fixture` and
`responders`:

```bash
python3 simulator/hosted/generate.py
```

## In CI

`.github/workflows/simulator.yml` runs on pull requests that touch the app, its modules, the build
or this directory, through android-simulator's reusable workflow
(`yschimke/android-simulator/.github/workflows/simulator-tests.yml`, at the tag that matches its
`version`). It builds the debug APK, installs that android-simulator release and the Python client
from the same tag, runs these tests (with JUnit XML for the job summary) and then
`android-simulator check` (the common checks) on the same APK, and uploads `build/simulator/` with
the failure evidence as the `simulator-report` artifact. A failing test saves the screen, the UI
tree and the logs to `$SIM_ARTIFACTS` (`build/simulator/artifacts` locally), through
`android_simulator.testing.CaptureOnFailure` in `support.py`.
