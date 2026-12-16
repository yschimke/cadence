package ee.schimke.cadence.podcasts

/**
 * The morning note after an overnight preparation: which episodes the next copy adds to the
 * headphones, so it reads as "what you'll be listening to". [episodeKeys] are the episodes it
 * announces, kept so the next morning only speaks up again for something new.
 */
data class NewEpisodesNotice(
  val title: String,
  val text: String,
  val episodeKeys: Set<String>,
)

/** Lines the notification body shows (Android's custom body keeps three). */
private const val MAX_LINES = 3

/** About one 13sp line at 1.3× font scale on a phone, so an entry never wraps into the footer. */
private const val MAX_LINE = 34

/**
 * The note for [state], or null when there is nothing to say: no episode is waiting to be added to
 * the headphones, or every one waiting was already in a note ([announced]). Episodes the last copy
 * put on the headphones don't count, and neither do updates or removals: only new listening.
 */
fun newEpisodesNotice(state: LocalPodcastState, announced: Set<String>): NewEpisodesNotice? {
  if (!state.readyForDevice() || state.upToDateOnDevice()) return null
  val copied = state.lastCopied?.episodes.orEmpty().map { it.episodeKey }.toSet()
  val added = deviceManifest(state.library).episodes.filter { it.episodeKey !in copied }
  if (added.isEmpty() || added.all { it.episodeKey in announced }) return null

  val minutes = added.sumOf { episode -> episode.sections.sumOf { it.endMs - it.startMs } } / 60_000
  val title =
    (if (added.size == 1) "New episode ready" else "${added.size} new episodes ready") +
      " · ${duration(minutes)}"
  val footer = if (state.target.isBlank()) "Plug in your headphones to finish setup" else null
  val room = MAX_LINES - (if (footer != null) 1 else 0)
  val shown = if (added.size <= room) added else added.take(room - 1)
  val lines = shown.map(::line).toMutableList()
  if (shown.size < added.size) lines += "and ${added.size - shown.size} more"
  footer?.let { lines += it }
  return NewEpisodesNotice(title, lines.joinToString("\n"), added.map { it.episodeKey }.toSet())
}

private fun line(episode: DeviceEpisode): String {
  val text =
    if (episode.podcastTitle.isBlank()) episode.title
    else "${episode.podcastTitle}: ${episode.title}"
  return if (text.length <= MAX_LINE) text else text.take(MAX_LINE - 1).trimEnd() + "…"
}

private fun duration(minutes: Long): String =
  when {
    minutes < 1 -> "<1m"
    minutes < 60 -> "${minutes}m"
    minutes % 60 == 0L -> "${minutes / 60}h"
    else -> "${minutes / 60}h ${minutes % 60}m"
  }
