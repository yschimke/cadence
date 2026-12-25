package ee.schimke.cadence.wear.widgets

import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.cadence.wear.widgets.NowPlayingLayout.Slot
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

val NowPlayingLayoutTest by testSuite {
  test("everything fits in a tall slot") {
    val layout = layout(largeRound)
    assertTrue(layout.showPodcast)
    assertEquals(22f, layout.laneHeight)
    assertEquals(10f, layout.gap)
  }

  for (slot in stockSlots) {
    test("title lane and buttons fit a ${slot.width} by ${slot.height} slot") {
      val layout = layout(slot)
      val lane = assertNotNull(layout.laneHeight)
      assertTrue(19f + lane + 2 * layout.gap + 56f <= slot.height, "$layout")
    }
  }

  test("lane runs past the padding almost to the edge") {
    for (slot in stockSlots) assertEquals(4f, layout(slot).laneMargin, "$slot")
  }

  test("lane stays inside a rounded container") {
    for (slot in listOf(smallRound, largeRound)) {
      val margin = layout(slot).laneMargin
      assertTrue(margin > 4f, "$slot: $margin")
      assertTrue(margin < slot.horizontalPadding, "$slot: $margin")
    }
  }

  test("lane goes when large text leaves no room") {
    val slot = stockSlots.last()
    val layout = layout(slot, fontScale = 1.3f)
    assertNull(layout.laneHeight)
    assertTrue(19f * 1.3f + layout.gap + 56f <= slot.height)
  }

  test("podcast name stays without a lane when it fits") {
    val layout = layout(stockSlots.first(), hasLane = false)
    assertTrue(layout.showPodcast)
    assertNull(layout.laneHeight)
  }
}

/** What the Wear OS 7.1 emulator gave a tile and a large widget at 227 dp, then at 216 dp. */
private val stockSlots =
  listOf(165.6f to 114.2f, 187.4f to 112f, 156.8f to 109f, 177.5f to 96f).map { (width, height) ->
    Slot(width, height, horizontalPadding = 8f, verticalPadding = 8f, cornerRadius = 26f)
  }

/** Glance Wear's own sizes for Samsung's list, with fully rounded ends. */
private val smallRound = Slot(150f, 120f, 29f, 16f, 999f)

private val largeRound = Slot(160f, 136f, 35f, 16f, 999f)

private fun layout(slot: Slot, fontScale: Float = 1f, hasLane: Boolean = true) =
  NowPlayingLayout.of(slot, fontScale, hasLane)
