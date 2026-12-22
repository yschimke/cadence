package ee.schimke.cadence.wear.widgets

import kotlin.math.sqrt

/**
 * What the large now playing widget has room for, in dp. The slots differ a lot in height: 136 dp
 * in a Samsung-style list, 109 to 114 dp as a tile and only 96 dp as a large widget on a small
 * watch.
 *
 * The episode title and full-size buttons always stay. When space is short the podcast name goes
 * first, then the gaps and the swimming lane shrink, then the lane goes too.
 *
 * The lane runs almost from side to side: past the widget's padding, up to a small margin from the
 * edge of the container, or from its curve where the container is still rounded at that height.
 */
internal data class NowPlayingLayout(
  val showPodcast: Boolean,
  /** Height of the swimming lane, or null when it doesn't fit. */
  val laneHeight: Float?,
  /** Space between the lane and each side of the container, padding included. */
  val laneMargin: Float,
  /** Vertical space between title, lane and buttons. */
  val gap: Float,
) {
  /** The space a watch gives the widget: the content size, and the container around it. */
  data class Slot(
    val width: Float,
    val height: Float,
    val horizontalPadding: Float,
    val verticalPadding: Float,
    val cornerRadius: Float,
  )

  companion object {
    const val PlayButton = 56f

    // Line heights of titleMedium and bodySmall as drawn, which grow with the watch's font size.
    private const val TitleLine = 19f
    private const val PodcastLine = 16f

    private const val FullLane = 22f
    private const val MinLane = 12f
    private const val FullGap = 10f
    private const val MinGap = 4f
    private const val EdgeMargin = 4f

    fun of(slot: Slot, fontScale: Float, hasLane: Boolean): NowPlayingLayout {
      val title = TitleLine * fontScale
      val podcast = PodcastLine * fontScale
      val spare = slot.height - title - PlayButton
      val fullLane = if (hasLane) FullLane + FullGap else 0f
      if (spare >= podcast + FullGap + fullLane) {
        return NowPlayingLayout(
          showPodcast = true,
          laneHeight = FullLane.takeIf { hasLane },
          laneMargin = laneMargin(slot, title + podcast + FullGap),
          gap = FullGap,
        )
      }
      if (hasLane) {
        val gap = ((spare - FullLane) / 2).coerceIn(MinGap, FullGap)
        val lane = minOf(FullLane, spare - 2 * gap)
        if (lane >= MinLane) {
          return NowPlayingLayout(false, lane, laneMargin(slot, title + gap), gap)
        }
      }
      return NowPlayingLayout(false, null, EdgeMargin, spare.coerceIn(MinGap, FullGap))
    }

    /**
     * The margin that keeps a lane starting [top] below the padding inside the rounded container.
     */
    private fun laneMargin(slot: Slot, top: Float): Float {
      val radius =
        minOf(
          slot.cornerRadius,
          slot.width / 2 + slot.horizontalPadding,
          slot.height / 2 + slot.verticalPadding,
        )
      val aboveCurveEnd = (radius - slot.verticalPadding - top).coerceAtLeast(0f)
      return EdgeMargin + radius - sqrt(radius * radius - aboveCurveEnd * aboveCurveEnd)
    }
  }
}
