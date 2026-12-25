package ee.schimke.cadence

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

val ScreenLinksTest by testSuite {
  test("links name screens in kebab case") {
    assertEquals(Settings, ScreenLinks.screenForLink("cadence://screen/settings"))
    assertEquals(
      BluetoothControls,
      ScreenLinks.screenForLink("cadence://screen/bluetooth-controls"),
    )
    assertEquals(AddPodcasts, ScreenLinks.screenForLink("CADENCE://screen/Add-Podcasts/?x=1"))
    assertEquals(Home, ScreenLinks.screenForLink("cadence://screen/home"))
  }

  test("other links name nothing") {
    assertNull(ScreenLinks.screenForLink("cadence://screen/device-files"))
    assertNull(ScreenLinks.screenForLink("cadence://screen/"))
    assertNull(ScreenLinks.screenForLink("other://screen/settings"))
  }

  test("open sets the pending screen only for a known link") {
    val links = ScreenLinks()
    assertFalse(links.open("cadence://screen/nowhere"))
    assertNull(links.pending)
    assertTrue(links.open("cadence://screen/file-sync"))
    assertEquals(FileSync, links.pending)
  }
}
