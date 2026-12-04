package ee.schimke.cadence

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScreenLinksTest {
  @Test
  fun linksNameScreensInKebabCase() {
    assertEquals(Settings, ScreenLinks.screenForLink("cadence://screen/settings"))
    assertEquals(
      BluetoothControls,
      ScreenLinks.screenForLink("cadence://screen/bluetooth-controls"),
    )
    assertEquals(AddPodcasts, ScreenLinks.screenForLink("CADENCE://screen/Add-Podcasts/?x=1"))
    assertEquals(Home, ScreenLinks.screenForLink("cadence://screen/home"))
  }

  @Test
  fun otherLinksNameNothing() {
    assertNull(ScreenLinks.screenForLink("cadence://screen/device-files"))
    assertNull(ScreenLinks.screenForLink("cadence://screen/"))
    assertNull(ScreenLinks.screenForLink("other://screen/settings"))
  }

  @Test
  fun openSetsThePendingScreenOnlyForAKnownLink() {
    val links = ScreenLinks()
    assertFalse(links.open("cadence://screen/nowhere"))
    assertNull(links.pending)
    assertTrue(links.open("cadence://screen/file-sync"))
    assertEquals(FileSync, links.pending)
  }
}
