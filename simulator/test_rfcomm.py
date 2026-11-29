"""The OpenSwim Pro's RFCOMM control channel: a renamed headset is probed and verified, then the
working mode and an EQ preset round-trip, the headset played by peers/openswim.py."""
import time
import unittest

# support first: it puts peers/ on the path that openswim is imported from.
from support import FEF0, HEADSET, SimulatorTestCase
from openswim import EQUALIZER, QUERY_STATE, REQUEST, WORKING_MODE, OpenSwimHeadset

CONNECT = "android.permission.BLUETOOTH_CONNECT"


class OpenSwimRfcommTest(SimulatorTestCase):
    scenario = "rfcomm"

    @classmethod
    def setUpClass(cls) -> None:
        super().setUpClass()
        cls.headset = OpenSwimHeadset(HEADSET).attach(cls.sim)
        sim = cls.sim
        sim.permissions(grant=[CONNECT, "android.permission.POST_NOTIFICATIONS"])
        sim.wait_still()
        SimulatorTestCase.enable_headphone_controls(cls)
        sim.tap("Bluetooth controls")

    def await_requests(self, count: int, timeout: float = 15) -> None:
        deadline = time.time() + timeout
        while len(self.headset.requests) < count and time.time() < deadline:
            time.sleep(0.5)
        self.sim.wait_still()

    def test_1_renamed_headset_is_probed_and_verified(self):
        sim = self.sim
        self.assertIn("No Shokz headphones connected", sim.texts())
        mark = sim.mark()
        # Not named "OpenSwim Pro": Cadence trusts it only once it answers the probe.
        sim.cmd("bluetooth", op="connect", address=HEADSET, name="Pool Phones", battery=70, uuids=[FEF0])
        opened = sim.wait_event("rfcomm", since=mark, op="open", timeout=20)
        self.assertEqual(FEF0, opened["uuid"])
        self.await_requests(1)
        probe = self.headset.requests[0]
        self.assertEqual(REQUEST, probe.type)
        self.assertEqual(QUERY_STATE, probe.command)
        self.assertEqual(0x7649, probe.seed)
        sim.wait_for("Pool Phones")
        self.shot("verified")
        texts = sim.texts()
        self.assertIn(HEADSET, texts)
        self.assertTrue(any(t.startswith("70%") for t in texts), texts)
        self.assertEqual([], self.headset.errors)

    def test_2_mp3_mode_round_trips(self):
        before = len(self.headset.requests)
        self.sim.tap("MP3")
        self.await_requests(before + 1)
        request = self.headset.requests[before]
        self.assertEqual((WORKING_MODE, 1, 0x7649), (request.command, request.value, request.seed))
        self.sim.wait_for("Playing from headphone storage. The headset does not report track details.")
        self.shot("mp3")

    def test_3_vocal_eq_round_trips(self):
        before = len(self.headset.requests)
        self.sim.tap("Vocal", scroll=True)
        self.await_requests(before + 1)
        request = self.headset.requests[before]
        self.assertEqual((EQUALIZER, 2, 0x742D), (request.command, request.value, request.seed))
        self.shot("eq-vocal")

    def test_4_each_exchange_closes_its_socket(self):
        rfcomm = [e for e in self.sim.events if e["event"] == "rfcomm"]
        sockets = {e["socket"] for e in rfcomm}
        self.assertEqual(len(self.headset.requests), len(sockets))
        for socket in sockets:
            ops = [e["op"] for e in rfcomm if e["socket"] == socket]
            self.assertEqual(["open", "write", "close"], ops, f"socket {socket}")
        self.assertEqual([], self.headset.errors)
        self.assertNoAppErrors()


if __name__ == "__main__":
    unittest.main()
