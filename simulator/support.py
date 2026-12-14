"""What every Cadence simulator scenario shares: the APK, the output directory and the launch."""
from __future__ import annotations

import os
import sys
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, os.path.join(HERE, "peers"))

from android_simulator import Simulator  # noqa: E402
from android_simulator.testing import CaptureOnFailure  # noqa: E402

APK = os.environ.get(
    "CADENCE_APK", os.path.join(ROOT, "composeApp/build/outputs/apk/debug/composeApp-debug.apk")
)
OUT = os.environ.get("CADENCE_SIMULATOR_OUT", os.path.join(ROOT, "build/simulator"))
POOL = os.path.join(HERE, "fixtures/pool.yaml")
DRIVE = os.path.join(HERE, "fixtures/drive.yaml")
HEADSET = "A4:C1:38:00:5A:02"
FEF0 = "0000fef0-0000-1000-8000-00805f9b34fb"


class SimulatorTestCase(CaptureOnFailure, unittest.TestCase):
    """One simulator for the class, started from [state] fixtures with the home screen.

    Each test's screenshots go to `build/simulator/<scenario>/`, with the simulator's log. A test
    that fails or errors also saves the screen, the UI tree and the logs to `$SIM_ARTIFACTS` (else
    `build/simulator/artifacts`), from the class's `sim`.
    """

    scenario = "cadence"
    state: list = []
    sim: Simulator

    @classmethod
    def setUpClass(cls) -> None:
        if not os.path.exists(APK):
            raise unittest.SkipTest(f"no APK at {APK}: build :composeApp:assembleDebug or set CADENCE_APK")
        cls.out = os.path.join(OUT, cls.scenario)
        os.makedirs(cls.out, exist_ok=True)
        cls.shots = 0
        cls.sim = Simulator([APK], args=["--launcher", "--browser", "none"], state=cls.state,
                            log=os.path.join(cls.out, "sim.log"))
        try:
            cls.sim.wait_ready()
        except BaseException:
            cls.sim.close()
            raise

    @classmethod
    def tearDownClass(cls) -> None:
        cls.sim.close()

    def shot(self, label: str) -> None:
        type(self).shots += 1
        self.sim.screenshot(os.path.join(self.out, f"{self.shots:02d}-{label}.png"))

    def enable_headphone_controls(self) -> None:
        """Headphone controls are off until turned on in Settings; then Home has their button and
        the headphone widgets show the connected headset."""
        sim = self.sim
        if not sim.find("Bluetooth controls"):
            sim.tap("Settings")
            sim.tap("Headphone controls", scroll=True)
            sim.back()
        sim.wait_for("Bluetooth controls")

    def assertNoAppErrors(self) -> None:
        self.assertEqual([], self.sim.app_errors())
