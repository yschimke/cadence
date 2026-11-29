"""Cadence's system integrations at the pool: each home-screen widget renders with the headphones'
state, episode preparation waits for charging, and the first launch asks for nothing."""
import unittest

from support import POOL, SimulatorTestCase

HEADPHONE_WIDGET = "ee.schimke.cadence.widgets.HeadphoneControlsWidget"
PROVIDERS = {
    "ee.schimke.cadence.podcasts.CloudSyncWidget": ["Cloud sync", "podcasts"],
    "ee.schimke.cadence.podcasts.PodcastSyncWidget": ["Podcast sync", "Sync: no podcasts", "70%"],
    HEADPHONE_WIDGET: ["Headphone controls", "Switch to MP3", "70%"],
}


class IntegrationsTest(SimulatorTestCase):
    scenario = "integrations"
    state = [POOL]

    @classmethod
    def setUpClass(cls) -> None:
        super().setUpClass()
        cls.sim.permissions(policy="ask")
        cls.sim.wait_still()

    def test_1_first_launch_asks_for_no_permission(self):
        self.assertEqual([], [e for e in self.sim.events if e["event"] == "permissions"])
        self.shot("first-launch")

    def test_2_widgets_render(self):
        sim = self.sim
        sim.permissions(grant=["android.permission.BLUETOOTH_CONNECT"])
        self.enable_headphone_controls()
        # The widgets show the headset once Cadence has read it, which opening the controls does.
        sim.tap("Bluetooth controls")
        sim.wait_for("OpenSwim Pro")
        sim.back()
        providers = [p["provider"] for p in sim.cmd("widgets")["providers"]]
        self.assertEqual(sorted(PROVIDERS), sorted(providers))
        sim.cmd("home")
        sim.wait_still()
        for provider, wanted in PROVIDERS.items():
            with self.subTest(provider=provider):
                placed = sim.cmd("widget", action="add", provider=provider, cellX=0, cellY=0)
                try:
                    self.assertEqual("placed", placed["state"])
                    sim.wait_still(4000)
                    self.shot(provider.rsplit(".", 1)[-1])
                    shown = " | ".join(sim.texts())
                    for text in wanted:
                        self.assertIn(text, shown)
                finally:
                    sim.cmd("widget", action="remove", widgetId=placed["widgetId"])

    def test_3_episode_preparation_waits_for_charging(self):
        jobs = self.sim.cmd("jobs")["jobs"]
        work = [j for j in jobs if j["service"] == "androidx.work.impl.background.systemjob.SystemJobService"]
        self.assertTrue(any(j["charging"] for j in work), jobs)
        self.sim.cmd("battery", level=80, plugged="usb")
        self.sim.cmd("wait", ms=3000)
        self.assertEqual([], self.sim.notifications())

    def test_4_no_app_errors(self):
        self.sim.cmd("launch")
        self.sim.wait_still()
        self.assertNoAppErrors()


if __name__ == "__main__":
    unittest.main()
