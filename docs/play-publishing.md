# Android Play publishing

Releases publish `ee.schimke.cadence` to the **internal** track with `COMPLETED`
status: testers receive the release without a separate draft rollout. The
release-please workflow calls `release-build.yml` directly because tags made
with `GITHUB_TOKEN` do not trigger another workflow. Direct `v*` tag pushes
also publish.

A day after a release reaches internal testing, **Play promote (scheduled)**
(`play-promote-scheduled.yml`, hourly) promotes it on to closed testing (`alpha` /
`wear:alpha`) with **Play promote** (`play-promote.yml`), without rebuilding. Only
the latest GitHub release is promoted: one superseded within its day is skipped,
and the newer one gets its own full day. The day counts from the Play upload:
the release job attaches `play-internal.json` to the GitHub release when the
upload succeeds, listing which apps it uploaded, and only those are promoted. A
release without it (upload failed or skipped) is never promoted, and a later
re-upload for the same tag (e.g. Wear only) adds its app and restarts the day.
Closed testing goes through Play review
before testers get it. Repository variables control it:

| Variable | Effect |
| --- | --- |
| `PLAY_AUTO_CLOSED_TESTING` | `false` stops releases at internal testing. Unset or anything else promotes to `alpha`. |
| `PLAY_PROMOTE_DELAY_HOURS` | Hours on internal before promoting. Default `24`. |
| `PLAY_AUTO_PRODUCTION` | `true` also promotes `alpha` → `production` (and `wear:production`) in the same run. Set it once Play has granted production access. Play reviews it, then it goes live (or waits for **Publish** if managed publishing is on). |
| `PLAY_PRODUCTION_USER_FRACTION` | e.g. `0.2` makes the production release a staged rollout to that fraction instead of 100%. |

Each upload is dispatched once. To retry a failed promotion, or promote early,
run **Actions → Play promote**.

The workflow builds and publishes `:composeApp:publishReleaseBundle` to the phone
internal track and `:wearApp:publishReleaseBundle` to `wear:internal`, the Wear OS
internal track. Both bundles use the same upload key. Wear version codes use a
1,000,000,000 offset from the phone version code to keep the two artifacts
distinct. Release Please updates both version names. The workflow then publishes
`:composeApp:publishReleaseListing` for the checked-in English (UK) title,
descriptions and graphics in `composeApp/src/main/play`. Set the repository
variable `PLAY_PUBLISH_LISTING=false` to skip listing changes. Listings are
app-wide, so edits can affect the production listing too.

Manual **Release** dispatches build artifacts by default. Select
`publish_play=true` to publish an existing tag deliberately. Workflow changes
apply from the selected workflow ref; app sources are checked out at `tag`.
Use a new version code for each new upload; rerunning a published version
will be rejected by Play. Existing version codes are derived from the
release-please version and must exceed the highest uploaded Play version.

Play Console's foreground service declarations need a video for each
permission. Record them with `scripts/record-fgs-videos.py`; see
[foreground service evidence videos](play-fgs-videos.md).

## Firebase project

- Project: [cadence-yschimke](https://console.firebase.google.com/project/cadence-yschimke/overview)
- Android app ID: `1:684558084231:android:c84c0837583aa6558f7022`
- Analytics property: `560895325` (separate from Terrazzo and other apps)
- `GOOGLE_SERVICES_JSON` is configured in this GitHub repository.

## Required repository secrets

- `SIGNING_KEYSTORE`: base64 of the existing Play upload keystore.
- `CADENCE_KEYSTORE_PASSWORD`, `CADENCE_KEY_ALIAS`, `CADENCE_KEY_PASSWORD`:
  signing credentials. Keep the established upload key.
- `PLAY_SERVICE_ACCOUNT_JSON`: raw JSON for a service account authorized
  for this app's testing releases and store presence in Play Console (and
  production releases, for `PLAY_AUTO_PRODUCTION`).
- `GOOGLE_SERVICES_JSON`: base64 of `composeApp/google-services.json` for the
  Firebase Android app registered with package `ee.schimke.cadence`.

Publishing fails early if these are missing rather than silently succeeding
without a rollout or telemetry. Build-only dispatches need no publishing
secrets. Firebase config is written before any Gradle call. Builds with no
config resolve neither the Firebase plugins nor SDKs. A configured build
uses Firebase's startup provider for Analytics and uncaught-crash reporting;
Crashlytics' Gradle plugin handles mapping upload for minified releases.
No custom event payloads or nonfatal exception forwarding are added.
Advertising-ID and ad-attribution permissions are removed, matching Terrazzo.
Firebase installation/app-instance identifiers remain and must still be
disclosed under Device or other IDs in Data safety.

## Firebase and Console setup

1. Create a dedicated Firebase project, enable Google Analytics, and register
   the Android package above. Download its `google-services.json` and save
   the base64 contents as `GOOGLE_SERVICES_JSON` in this repository.
2. Enable Crashlytics for that Android app. Install a configured release,
   exercise it, and verify Analytics events in DebugView. On a local test
   build only, trigger an uncaught crash, restart the app, and confirm it
   arrives in Crashlytics. SDK wiring alone does not prove ingestion.
3. Check Play's app setup, privacy policy URL, Data safety declarations,
   content rating, and internal tester access. The checked-in privacy policy
   discloses the Firebase SDKs. Review the declarations against
   [Firebase's SDK disclosure guidance](https://firebase.google.com/docs/android/play-data-disclosure)
   before distributing a build with telemetry. These Console forms are not
   managed by Gradle Play Publisher.
4. Publish a new release and check **Android publishing** in the job summary,
   the internal track's version and rollout status, and the store listing.

The Play app and its Wear OS form factor must already exist. Before the first
Wear upload, check that its version code exceeds any previously uploaded Wear
version and has not already been used by another bundle. Wear store screenshots
and a testing release are required before completing Wear OS opt-in in Play
Console. If Play still
marks the app as draft, complete its required Console setup; a `COMPLETED`
API release may be rejected until that is resolved.
