"""The OpenSwim Pro with the phone offline, first at the pool (fixtures/pool.yaml): connected over
Bluetooth audio, then turned off and on. Then plugged in by USB (fixtures/drive.yaml), where its
Bluetooth is off: Cadence grants the SWIM PRO drive's folder and lets it go when it is unplugged."""
import unittest

# support first: it puts peers/ on the path that openswim is imported from.
from support import DRIVE, HEADSET, POOL, SimulatorTestCase
from openswim import OpenSwimHeadset

TREE = "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3A"


class PoolTest(SimulatorTestCase):
    scenario = "pool"
    state = [POOL]

    @classmethod
    def setUpClass(cls) -> None:
        super().setUpClass()
        # Granted up front: Cadence only reads the connected headphones with BLUETOOTH_CONNECT.
        cls.sim.permissions(policy="grant", grant=["android.permission.BLUETOOTH_CONNECT"])
        cls.sim.wait_still()

    def test_1_fixture_is_applied(self):
        events = [(e["event"], e.get("state")) for e in self.sim.events]
        self.assertIn(("bluetooth", "connected"), events)
        self.assertNotIn(("usb", "attached"), events)
        network = self.sim.cmd("network")
        self.assertEqual(("offline", False), (network["mode"], network["internet"]))

    def test_1b_headphones_are_shown_with_their_battery(self):
        sim = self.sim
        self.enable_headphone_controls()
        sim.tap("Bluetooth controls")
        self.shot("headphones")
        texts = sim.texts()
        self.assertIn("OpenSwim Pro", texts)
        self.assertIn(HEADSET, texts)
        self.assertTrue(any(t.startswith("70%") for t in texts), texts)

    @unittest.expectedFailure
    def test_1c_headphone_battery_level_follows_the_headset(self):
        # Known bug: Cadence has no BATTERY_LEVEL_CHANGED receiver, so the level stays at 70%.
        # Drop expectedFailure once it updates.
        sim = self.sim
        sim.cmd("bluetooth", op="battery", address=HEADSET, level=55)
        try:
            sim.wait_for(textContains="55%", timeout=10)
        finally:
            sim.back()

    def test_2_turning_the_headphones_off_and_on_reconnects_them(self):
        sim = self.sim
        headset = OpenSwimHeadset(HEADSET).attach(sim)
        sim.tap("Bluetooth controls")
        sim.wait_for("OpenSwim Pro")
        headset.power_off()
        sim.wait_for("No Shokz headphones connected")
        self.shot("headphones-off")
        headset.power_on()
        sim.wait_for("OpenSwim Pro")
        self.shot("headphones-on-again")
        sim.back()
        # With no sources and the headset connected, Home still has the way back in.
        sim.wait_for("Bluetooth controls")
        self.assertNoAppErrors()


class DriveTest(SimulatorTestCase):
    scenario = "drive"
    state = [DRIVE]

    @classmethod
    def setUpClass(cls) -> None:
        super().setUpClass()
        cls.sim.permissions(policy="grant", grant=["android.permission.BLUETOOTH_CONNECT"])
        cls.sim.wait_still()

    def test_1_fixture_is_applied(self):
        events = [(e["event"], e.get("state")) for e in self.sim.events]
        for want in (("usb", "attached"), ("storage", "mounted")):
            self.assertIn(want, events)
        self.assertNotIn(("bluetooth", "connected"), events)

    def test_2_storage_offers_the_headphones_drive(self):
        sim = self.sim
        sim.tap(desc="Storage")
        self.shot("storage")
        texts = sim.texts()
        self.assertIn("No folders yet.", texts)
        self.assertIn("Your headphones", texts)
        self.assertIn("USB storage. Add its folder above to browse it.", texts)
        self.assertIn("Eject USB", texts)

    def test_3_adding_a_folder_opens_the_picker_on_the_drive(self):
        sim = self.sim
        mark = sim.mark()
        sim.tap("Add a folder", settle=False)
        pick = sim.wait_event("pick", since=mark, timeout=20)
        self.assertEqual("android.intent.action.OPEN_DOCUMENT_TREE", pick["action"])
        self.assertEqual(
            "content://com.android.externalstorage.documents/document/1A2B-3C4D%3A", pick["initialUri"]
        )
        answer = sim.cmd("pick", answer="next")
        self.assertEqual(("RESULT_OK", [TREE]), (answer["answer"], answer["uris"]))
        sim.wait_for("USB drive 1A2B-3C4D · whole drive")
        self.shot("granted")
        self.assertIn("SWIM PRO", sim.texts())

    def test_4_unplugging_unmounts_the_drive(self):
        sim = self.sim
        mark = sim.mark()
        sim.cmd("usb", op="detach")
        sim.wait_for("Nothing is plugged in by USB.")
        self.shot("unplugged")
        events = [(e["event"], e.get("state")) for e in sim.events[mark:]]
        self.assertIn(("storage", "unmounted"), events)
        self.assertIn(("usb", "detached"), events)
        self.assertNotIn("Eject USB", sim.texts())
        sim.back()
        self.assertNoAppErrors()


if __name__ == "__main__":
    unittest.main()
