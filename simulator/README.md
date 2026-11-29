# Simulator scenarios: Cadence at the pool

These tests run the real debug APK in
[android-simulator](https://github.com/yschimke/android-simulator) (Robolectric on the JVM: no
phone, emulator or headphones) with the devices Cadence talks to played by the test: the OpenSwim
Pro over Bluetooth audio and its RFCOMM control channel, and its SWIM PRO drive over USB.

| File | What it is |
| --- | --- |
| `fixtures/pool.yaml` | A `--state` fixture: the OpenSwim Pro connected (A2DP/HFP, 70%, offering `0xFEF0`), the SWIM PRO drive plugged in and mounted, the phone offline on 40% battery. |
| `fixtures/pool-headset.yaml` | The pool, with `peers/openswim.py` answering the headset's control channel, for manual runs. |
| `peers/openswim.py` | The OpenSwim Pro's side of the `A5 5A` RFCOMM protocol: decodes what the app writes (checking each request's CRC-16/Modbus seed), acknowledges it, and records it. Used in-process by the tests, or as a simulator peer. |
| `support.py` | The shared launch: one simulator per test class, screenshots and the simulator log under `build/simulator/<scenario>/`. |
| `test_rfcomm.py` | A renamed headset is probed (a state query) and verified; switching to MP3 and choosing the Vocal EQ each round-trip; every socket opens, writes once and closes. |
| `test_pool.py` | The fixture's headphones and drive are shown; adding a folder opens the picker on the drive and grants it; unplugging unmounts it. One known bug is an expected failure: the headphone battery level does not follow the headset. |
| `test_integrations.py` | Each home-screen widget renders with the headset's state, episode preparation waits for charging, and the first launch asks for no permission. |

## Run

```bash
pip install "git+https://github.com/yschimke/android-simulator@v0.7.0#subdirectory=clients/python"
./gradlew :composeApp:assembleDebug
export ANDROID_HOME=...                      # an SDK with platforms/android-36
export COMPOSE_PREVIEW_SIMULATOR_JAVA=...    # a JDK 21+
export SIM_CLI=/path/to/android-simulator    # optional; else android-simulator on the PATH
python3 -m unittest discover -s simulator -p 'test_*.py' -v
```

`CADENCE_APK` points at another APK; `CADENCE_SIMULATOR_OUT` moves the report from
`build/simulator`. They need android-simulator 0.7.0 or newer: Bluetooth audio, USB storage,
RFCOMM and the Python client came in 0.6.0, and the failure capture (`android_simulator.testing`)
in 0.7.0.

A manual run with the headphones answering:

```bash
android-simulator composeApp/build/outputs/apk/debug/composeApp-debug.apk \
  --state simulator/fixtures/pool-headset.yaml --launcher
```

Turn on Settings → Headphone controls, then open Bluetooth controls on Home.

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
