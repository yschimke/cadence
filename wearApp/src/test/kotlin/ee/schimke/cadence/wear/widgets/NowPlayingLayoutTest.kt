package ee.schimke.cadence.wear.widgets

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class NowPlayingLayoutTest {
  /** Width and height the watch gave the widget, measured on the Wear OS 7.1 emulator. */
  private val stockSlots = listOf(165.6f to 114.2f, 187.4f to 112f, 156.8f to 109f, 177.5f to 96f)

  @Test
  fun everythingFitsInATallSlot() {
    assertEquals(NowPlayingLayout(true, 22f, 10f, 6f), layout(170f, 136f))
  }

  @Test
  fun titleLaneAndButtonsFitEveryStockSlot() {
    for ((width, height) in stockSlots) {
      val layout = layout(width, height)
      val lane = assertNotNull(layout.laneHeight, "$width x $height")
      assertTrue(19f + lane + 2 * layout.gap + 56f <= height, "$width x $height: $layout")
      assertTrue(152f + 2 * layout.buttonGap <= width, "$width x $height: $layout")
    }
  }

  @Test
  fun laneGoesWhenLargeTextLeavesNoRoom() {
    val layout = layout(177.5f, 96f, fontScale = 1.3f)
    assertNull(layout.laneHeight)
    assertTrue(19f * 1.3f + layout.gap + 56f <= 96f)
  }

  @Test
  fun podcastNameStaysWithoutALaneWhenItFits() {
    val layout = layout(165.6f, 114.2f, hasLane = false)
    assertTrue(layout.showPodcast)
    assertNull(layout.laneHeight)
  }

  private fun layout(
    width: Float,
    height: Float,
    fontScale: Float = 1f,
    hasLane: Boolean = true,
  ) = NowPlayingLayout.of(width, height, fontScale, hasLane)
}
