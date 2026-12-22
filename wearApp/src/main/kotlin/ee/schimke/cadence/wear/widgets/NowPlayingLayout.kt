package ee.schimke.cadence.wear.widgets

/**
 * What the large now playing widget has room for, in dp. The slots differ a lot in height: 136 dp
 * in a Samsung-style list, 109 to 114 dp as a tile and only 96 dp as a large widget on a small
 * watch.
 *
 * The episode title and full-size buttons always stay. When space is short the podcast name goes
 * first, then the gaps and the swimming lane shrink, then the lane goes too.
 */
internal data class NowPlayingLayout(
  val showPodcast: Boolean,
  /** Height of the swimming lane, or null when it doesn't fit. */
  val laneHeight: Float?,
  /** Vertical space between title, lane and buttons. */
  val gap: Float,
  /** Horizontal space between the three buttons. */
  val buttonGap: Float,
) {
  companion object {
    const val PlayButton = 56f
    const val SkipButton = 48f

    // Line heights of titleMedium and bodySmall as drawn, which grow with the watch's font size.
    private const val TitleLine = 19f
    private const val PodcastLine = 16f

    private const val FullLane = 22f
    private const val MinLane = 12f
    private const val FullGap = 10f
    private const val MinGap = 4f
    private const val FullButtonGap = 6f

    fun of(widthDp: Float, heightDp: Float, fontScale: Float, hasLane: Boolean): NowPlayingLayout {
      val buttonGap = ((widthDp - PlayButton - 2 * SkipButton) / 2).coerceIn(0f, FullButtonGap)
      val fullLane = if (hasLane) FullLane + FullGap else 0f
      val spare = heightDp - TitleLine * fontScale - PlayButton
      if (spare >= PodcastLine * fontScale + FullGap + fullLane) {
        return NowPlayingLayout(true, FullLane.takeIf { hasLane }, FullGap, buttonGap)
      }
      if (hasLane) {
        val gap = ((spare - FullLane) / 2).coerceIn(MinGap, FullGap)
        val lane = minOf(FullLane, spare - 2 * gap)
        if (lane >= MinLane) return NowPlayingLayout(false, lane, gap, buttonGap)
      }
      return NowPlayingLayout(false, null, spare.coerceIn(MinGap, FullGap), buttonGap)
    }
  }
}
