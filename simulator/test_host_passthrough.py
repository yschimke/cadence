"""The host's own headset and drive, passed through to the simulated phone by android-simulator's
host bridges (`android_simulator.host`), each started as a peer as fixtures/host-*.yaml start
them. Here the hardware is stood in for: the headset's RFCOMM service is a TCP socket answering as
peers/openswim.py does, and the drive is a directory in a fake sysfs. On a Linux host with the real
ones, the same bridges relay to them (see README.md, "The real headset and drive")."""
import os
import subprocess
import sys
import tempfile
import time
import unittest
from pathlib import Path

# support first: it puts peers/ on the path that openswim is imported from.
from support import FEF0, HEADSET, SimulatorTestCase
from openswim import EQUALIZER, QUERY_STATE, REQUEST, WORKING_MODE, acknowledgement, decode

import android_simulator

try:
    from android_simulator.host.fake import FakeUsbHost, TcpDevice
except ImportError:  # an android-simulator before the host bridges
    FakeUsbHost = TcpDevice = None

CONNECT = "android.permission.BLUETOOTH_CONNECT"
DRIVE_UUID = "1A2B-3C4D"
# The bridges run as peers, in another Python: give it the android_simulator this one imported.
CLIENT = {"PYTHONPATH": os.path.dirname(os.path.dirname(os.path.abspath(android_simulator.__file__)))}


@unittest.skipIf(TcpDevice is None, "android_simulator.host is not in this android-simulator")
class HostPassthroughTest(SimulatorTestCase):
    scenario = "host-passthrough"

    @classmethod
    def setUpClass(cls) -> None:
        cls.requests = []
        cls.headset = TcpDevice(cls._answer)
        cls.tmp = tempfile.TemporaryDirectory()
        cls.host = FakeUsbHost(Path(cls.tmp.name))
        cls.record = os.path.join(cls.tmp.name, "headset.jsonl")
        # The host's opt-in list, empty: nothing of the host's is the phone's until it is allowed.
        cls.allowed = os.path.join(cls.tmp.name, "host-devices.json")
        cls.env = dict(CLIENT, ANDROID_SIMULATOR_HOST_DEVICES=cls.allowed)
        super().setUpClass()
        sim = cls.sim
        where = cls.host.where()
        sim.cmd("peer", op="start", name="headset", addresses=[HEADSET], env=CLIENT,
                command=[sys.executable, "-m", "android_simulator.host.bluetooth", HEADSET, "--no-connect",
                         "--uuid", "fef0", "--transport", cls.headset.address, "--record", cls.record])
        sim.cmd("peer", op="start", name="drive", events=["ready"], env=cls.env,
                command=[sys.executable, "-m", "android_simulator.host.usb", "--vendor", "05E3", "--product", "0761",
                         "--interval", "0.5", "--sys-root", where["sys_root"], "--mounts", where["mounts"],
                         "--dev-disk", where["dev_disk"]])
        sim.permissions(grant=[CONNECT, "android.permission.POST_NOTIFICATIONS"])
        sim.wait_still()

    @classmethod
    def tearDownClass(cls) -> None:
        super().tearDownClass()
        cls.headset.close()
        cls.tmp.cleanup()

    @classmethod
    def _answer(cls, data: bytes) -> bytes:
        request = decode(data)
        cls.requests.append(request)
        return acknowledgement(request)

    def await_requests(self, count: int, timeout: float = 20) -> None:
        deadline = time.time() + timeout
        while len(self.requests) < count and time.time() < deadline:
            time.sleep(0.3)
        self.sim.wait_still()

    def test_1_the_hosts_headset_is_probed_and_verified_through_the_bridge(self):
        sim = self.sim
        self.enable_headphone_controls()
        sim.tap("Bluetooth controls")
        sim.wait_still()
        sim.cmd("bluetooth", op="connect", address=HEADSET, name="Pool Phones", battery=70, uuids=[FEF0])
        self.await_requests(1)
        probe = self.requests[0]
        self.assertEqual((REQUEST, QUERY_STATE, 0x7649), (probe.type, probe.command, probe.seed))
        sim.wait_for("Pool Phones")
        self.shot("headset-verified")

    def test_2_mp3_mode_reaches_the_headset(self):
        before = len(self.requests)
        self.sim.tap("MP3")
        self.await_requests(before + 1)
        request = self.requests[before]
        self.assertEqual((WORKING_MODE, 1, 0x7649), (request.command, request.value, request.seed))
        self.sim.wait_for("Playing from headphone storage. The headset does not report track details.")
        self.shot("headset-mp3")

    def test_3_vocal_eq_reaches_the_headset(self):
        before = len(self.requests)
        self.sim.tap("Vocal", scroll=True)
        self.await_requests(before + 1)
        request = self.requests[before]
        self.assertEqual((EQUALIZER, 2, 0x742D), (request.command, request.value, request.seed))
        self.shot("headset-eq-vocal")

    def test_4_the_bridge_recorded_each_exchange_both_ways(self):
        import json

        with open(self.record) as f:
            frames = [json.loads(line) for line in f]
        sockets = {f["socket"] for f in frames}
        self.assertEqual(len(self.requests), len(sockets))
        for s in sockets:
            ops = [(f["dir"], f["op"]) for f in frames if f["socket"] == s]
            self.assertEqual([("app", "open"), ("app", "data"), ("device", "data"), ("app", "close")], ops)
        # What the device sent is what the app was given.
        rfcomm = [e for e in self.sim.events if e["event"] == "rfcomm" and e.get("op") == "write"]
        self.assertEqual(len(rfcomm), len(sockets))

    def test_5_the_hosts_drive_once_allowed_is_the_headphones_storage(self):
        sim = self.sim
        sim.back()
        sim.wait_still()
        self.host.plug_in(uuid=DRIVE_UUID, label="SWIM PRO")
        (self.host.mount_dir / "Podcasts").mkdir()
        (self.host.mount_dir / "Podcasts" / "episode.mp3").write_bytes(b"ID3" + bytes(64))
        time.sleep(2)  # four of the bridge's looks: it is mounted on the host, but not allowed
        self.assertEqual([], sim.cmd("usb")["devices"])
        mark = sim.mark()
        subprocess.run([sys.executable, "-m", "android_simulator.host.allow", "usb", "05E3:0761"],
                       env=dict(os.environ, **self.env), check=True, capture_output=True)
        mounted = sim.wait_event("storage", since=mark, state="mounted", timeout=20)
        self.assertEqual((DRIVE_UUID, "SWIM PRO"), (mounted["uuid"], mounted["label"]))
        devices = sim.cmd("usb")["devices"]
        self.assertEqual([("05E3", "0761", "SWIM PRO", DRIVE_UUID)],
                         [(d["vendorId"], d["productId"], d["product"], d.get("volume")) for d in devices])
        # Where a phone mounts it: /storage/<UUID>, the host's mount point behind it.
        listing = sim.cmd("files", op="list", path=f"/storage/{DRIVE_UUID}/Podcasts")
        self.assertEqual(["episode.mp3"], [e["name"] for e in listing["entries"]])
        self.assertEqual(str(self.host.mount_dir.resolve() / "Podcasts"), listing["hostPath"])

        sim.tap("Storage")
        sim.wait_for("Your headphones")
        mark = sim.mark()
        sim.tap("Add a folder")
        pick = sim.wait_event("pick", since=mark, timeout=20)
        # Cadence opens the picker on the drive it found by its USB ids.
        self.assertTrue(pick["initialUri"].endswith(f"/document/{DRIVE_UUID}%3A"), pick)
        sim.cmd("pick", answer=pick["id"])  # "Use this folder" where it opened
        sim.wait_for(f"USB drive {DRIVE_UUID} · whole drive")
        self.shot("drive-granted")

    def test_6_unplugging_on_the_host_unplugs_the_phones(self):
        sim = self.sim
        mark = sim.mark()
        self.host.unplug()
        sim.wait_event("storage", since=mark, state="unmounted", timeout=20)
        sim.wait_for("Nothing is plugged in by USB.")
        self.assertEqual([], sim.cmd("usb")["devices"])
        self.shot("drive-unplugged")
        self.assertNoAppErrors()


if __name__ == "__main__":
    unittest.main()
