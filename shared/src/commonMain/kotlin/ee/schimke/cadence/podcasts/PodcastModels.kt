package ee.schimke.cadence.podcasts

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okio.ByteString.Companion.encodeUtf8

val podcastJson = Json {
  encodeDefaults = true
  ignoreUnknownKeys = true
}

@Serializable
data class Episode(
  val backend: String,
  val id: String,
  val title: String,
  val audioUrl: String,
  val durationMs: Long,
  val positionMs: Long = 0,
  val revision: String,
  // An immutable enclosure version. Changes (including dynamic ads) require a new version.
  val audioVersion: String,
  val extension: String = "mp3",
  // Stable source-specific show identity. Empty for old snapshots without show metadata.
  val podcastId: String = "",
  val podcastTitle: String = "",
  val summary: String = "",
  val transcriptUrl: String = "",
  val published: String = "",
  // The show's cover art, when the source names one (RSS `itunes:image`).
  val artwork: String = "",
  /**
   * Zip archives or raw MP3 tracks to join, in order, into this episode's audio instead of fetching
   * [audioUrl] (Libro.fm books without a single-file download, or multi-file Audiobookshelf MP3
   * books). Set just before downloading when links expire; never persisted with credentials.
   */
  val audioParts: List<String> = emptyList(),
  /**
   * The lengths of the original audio files this episode was joined from, in order (a Libro.fm
   * book's MP3 tracks), once downloaded and measured; empty otherwise. Splitting by chapter copies
   * each as its own file, unchanged.
   */
  val trackMs: List<Long> = emptyList(),
  /**
   * Where chapters start, in ms, after the first (which starts at 0): from the feed's chapter
   * index, or the audio's own chapter marks, once read. Empty when unknown or there are none.
   */
  val chapterMs: List<Long> = emptyList(),
  /**
   * A Podcasting 2.0 chapter index (`<podcast:chapters>` JSON) for this episode, if the feed has
   * one.
   */
  val chaptersUrl: String = "",
  /**
   * Request headers attached right before downloading from an authenticated server (Audiobookshelf,
   * Jellyfin). Never serialized to local storage, USB manifests or cloud sync.
   */
  @Transient val downloadHeaders: Map<String, String> = emptyMap(),
) {
  val key: String
    get() = digest("$backend\u0000$id")

  /**
   * Cover art to show beside the episode: the source's own, else Pocket Casts' public artwork for
   * the show. Null when neither is known.
   */
  val artworkUrl: String?
    get() =
      artwork.takeIf { it.startsWith("https://") }
        ?: podcastId
          .removePrefix("pocket-casts:")
          .takeIf {
            podcastId.startsWith("pocket-casts:") && it.matches(Regex("[A-Za-z0-9-]{1,100}"))
          }
          ?.let { "https://static.pocketcasts.com/discover/images/200/$it.jpg" }

  fun validate() {
    require(
      backend.isNotBlank() && id.isNotBlank() && revision.isNotBlank() && audioVersion.isNotBlank(),
    )
    require(durationMs in 1..2_592_000_000L && positionMs in 0..durationMs) {
      "Invalid episode duration or position"
    }
    require(extension in listOf("mp3", "m4a", "ogg", "opus", "flac", "wav")) {
      "Unsupported audio format"
    }
    require(audioUrl.startsWith("https://")) { "Audio requires an HTTPS enclosure URL" }
    require(audioParts.all { it.startsWith("https://") }) { "Audio parts require HTTPS URLs" }
    require(audioParts.isEmpty() || extension == "mp3") { "Only MP3 tracks can be joined" }
    require(trackMs.all { it > 0 }) { "Invalid track length" }
    require(
      chapterMs.all { it in 1 until durationMs } && chapterMs == chapterMs.sorted().distinct(),
    ) {
      "Invalid chapter starts"
    }
    require(chaptersUrl.isBlank() || chaptersUrl.startsWith("https://"))
  }
}

@Serializable
data class PlaylistSnapshot(
  val schema: Int = 1,
  val name: String,
  val episodes: List<Episode>,
) {
  fun validate() {
    require(schema == 1 && name.isNotBlank()) { "Unsupported or unnamed snapshot" }
    require(episodes.size <= 1000) { "A snapshot may contain at most 1000 episodes" }
    episodes.forEach(Episode::validate)
    require(episodes.map { it.key }.distinct().size == episodes.size) { "Duplicate episodes" }
  }
}

/** The part length "By time" uses until one is chosen. */
const val DEFAULT_PART_MINUTES = 30

/** How prepared audio is cut into files for the headphones. */
@Serializable
enum class SplitMode {
  /** One file per episode, apart from cutting at your position. */
  Whole,
  /** Parts of [Segmentation.chunkMinutes] each. */
  Time,
  /**
   * One file per chapter, where the episode has chapter information; otherwise left whole. Books
   * that came as separate tracks keep those original files.
   */
  Chapters,
}

@Serializable
data class Segmentation(
  val splitAtPosition: Boolean = true,
  val chunkMinutes: Int = 0,
  val chunkFormat: String = "mp3",
  // Leave out audio before the imported position. Defaults off so stored manifests stay valid.
  val skipListened: Boolean = false,
  val trimStartSeconds: Int = 0,
  val trimEndSeconds: Int = 0,
  /**
   * How to cut episodes into files. Null in settings saved before there was a choice: they split by
   * time when [chunkMinutes] is set, else not at all.
   */
  val split: SplitMode? = null,
) {
  val splitMode: SplitMode
    get() = split ?: if (chunkMinutes > 0) SplitMode.Time else SplitMode.Whole

  fun validate() {
    require(chunkFormat in listOf("mp3", "m4a"))
    require(chunkMinutes in 0..120) { "Chunks must be 0 (off) or 1–120 minutes" }
    require(trimStartSeconds in 0..3600 && trimEndSeconds in 0..3600)
  }
}

@Serializable
data class Section(
  val id: String,
  val episodeKey: String,
  val audioVersion: String,
  val startMs: Long,
  val endMs: Long,
  val fileName: String,
)

/** `m:ss` or `h:mm:ss`. */
fun formatTime(ms: Long): String {
  val seconds = ms / 1000
  val h = seconds / 3600
  val m = seconds / 60 % 60
  val s = (seconds % 60).toString().padStart(2, '0')
  return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$s" else "$m:$s"
}

/** Convert an episode timeline fraction to a whole-second position, preserving the exact end. */
fun scrubPosition(fraction: Float, durationMs: Long): Long {
  require(durationMs > 0 && fraction.isFinite())
  val clamped = fraction.coerceIn(0f, 1f)
  return if (clamped == 1f) durationMs else ((clamped * durationMs).toLong() / 1000) * 1000
}

fun digest(value: String): String = value.encodeUtf8().sha256().hex()

fun segment(episode: Episode, config: Segmentation): List<Section> {
  episode.validate()
  config.validate()
  val mode = config.splitMode
  if (mode == SplitMode.Chapters && episode.trackMs.isNotEmpty())
    return trackSections(episode, config)
  val start = config.trimStartSeconds * 1000L
  val end = episode.durationMs - config.trimEndSeconds * 1000L
  require(start < end) { "Trim exceeds the length of ${episode.title}" }
  // Once the listener has reached the trimmed outro, no playable audio remains.
  if (config.skipListened && episode.positionMs >= end && episode.positionMs > 0) return emptyList()
  val resumable = episode.positionMs > start && episode.positionMs < end
  val boundaries =
    mutableListOf(if (config.skipListened && resumable) episode.positionMs else start)
  if (config.splitAtPosition && resumable && !config.skipListened) boundaries += episode.positionMs
  // Chapter starts inside what's left become cuts too; an episode without any stays whole.
  if (mode == SplitMode.Chapters)
    boundaries += episode.chapterMs.filter { it > boundaries.first() && it < end }
  boundaries += end
  boundaries.sort()
  // "By time" chosen for one podcast while the library keeps episodes whole has no part length of
  // its own yet; it still splits, at the default length.
  val chunk =
    if (mode == SplitMode.Time) config.chunkMinutes.takeIf { it > 0 } ?: DEFAULT_PART_MINUTES else 0
  val ranges =
    boundaries.distinct().zipWithNext().flatMap { (start, end) ->
      val size = if (chunk == 0) end - start else chunk * 60_000L
      buildList {
        var offset = start
        while (offset < end) {
          val next = minOf(end, offset + size)
          add(offset to next)
          offset = next
          require(size > 0 && this.size <= 10_000) { "Too many sections" }
        }
      }
    }
  require(ranges.size <= 10_000) { "Too many sections" }
  // Only the untouched whole file keeps the source format; any clipped range is re-encoded.
  val whole = ranges.size == 1 && ranges[0] == 0L to episode.durationMs
  return ranges.map { (start, end) ->
    val id = digest("${episode.key}|${episode.audioVersion}|$start|$end")
    val title =
      episode.title.replace(Regex("[^a-zA-Z0-9]"), "_").take(40).trim('_').ifBlank { "episode" }
    val name = "$title-${episode.key.take(8)}-${start.toString().padStart(12, '0')}-$id"
    Section(
      id,
      episode.key,
      episode.audioVersion,
      start,
      end,
      "$name.${if (whole) episode.extension else config.chunkFormat}",
    )
  }
}

/**
 * Where each original track sits on [Episode]'s timeline, as (start, end) in ms. Measured lengths
 * can drift from the listed duration, so the ends are clamped and the last track ends the episode.
 */
fun Episode.trackRanges(): List<Pair<Long, Long>> {
  var start = 0L
  return trackMs
    .mapIndexed { index, length ->
      val end = if (index == trackMs.lastIndex) durationMs else minOf(start + length, durationMs)
      (start to end).also { start = end }
    }
    .filter { (from, to) -> to > from }
}

/** One section per original track, each the untouched file; finished tracks left out if asked. */
private fun trackSections(episode: Episode, config: Segmentation): List<Section> {
  val title =
    episode.title.replace(Regex("[^a-zA-Z0-9]"), "_").take(40).trim('_').ifBlank { "episode" }
  return episode
    .trackRanges()
    .filter { (_, end) -> !config.skipListened || end > episode.positionMs }
    .map { (start, end) ->
      val id = digest("${episode.key}|${episode.audioVersion}|$start|$end")
      val name = "$title-${episode.key.take(8)}-${start.toString().padStart(12, '0')}-$id"
      Section(id, episode.key, episode.audioVersion, start, end, "$name.${episode.extension}")
    }
}

@Serializable
data class Manifest(val episode: Episode, val config: Segmentation, val sections: List<Section>)

@Serializable
data class Completion(
  val sectionId: String,
  val observedRevision: String,
  val episodeKey: String,
  val audioVersion: String,
  val startMs: Long,
  val endMs: Long,
)

@Serializable
data class EpisodeProgress(
  val audioVersion: String,
  val observedRevision: String,
  val positionMs: Long,
  val updatedAtMs: Long,
)

/**
 * Only contiguous completion after the backend position advances playback; gaps never skip audio.
 */
fun advancedPosition(
  episode: Episode,
  completions: List<Completion>,
  config: Segmentation? = null,
): Long {
  var position = episode.positionMs
  var advanced = false
  val intervals =
    completions
      .filter {
        it.episodeKey == episode.key &&
          it.audioVersion == episode.audioVersion &&
          it.observedRevision == episode.revision
      }
      .sortedBy { it.startMs }
  for (interval in intervals) {
    if (
      config != null &&
        position < config.trimStartSeconds * 1000L &&
        interval.startMs == config.trimStartSeconds * 1000L
    )
      position = interval.startMs
    if (interval.startMs <= position && interval.endMs > position) {
      position = minOf(interval.endMs, episode.durationMs)
      advanced = true
    }
  }
  if (config != null && advanced && position >= episode.durationMs - config.trimEndSeconds * 1000L)
    position = episode.durationMs
  return position
}

/** Where the current playlist came from, so it can be refreshed from the same place. */
@Serializable
enum class PodcastSourceKind {
  PocketCasts,
  Rss,
  Gpodder,
  Overcast,
  Snapshot,
  LibroFm,
  Audiobookshelf,
  Subsonic,
  Jellyfin,
  Plex,
}

/** The service's name, as the home screen and the replace warning show it. */
val PodcastSourceKind?.title: String
  get() =
    when (this) {
      PodcastSourceKind.PocketCasts -> "Pocket Casts"
      PodcastSourceKind.LibroFm -> "Libro.fm"
      PodcastSourceKind.Audiobookshelf -> "Audiobookshelf"
      PodcastSourceKind.Subsonic -> "Subsonic"
      PodcastSourceKind.Jellyfin -> "Jellyfin"
      PodcastSourceKind.Plex -> "Plex"
      PodcastSourceKind.Rss -> "Podcast feed"
      PodcastSourceKind.Gpodder -> "gpodder"
      PodcastSourceKind.Overcast -> "Overcast"
      PodcastSourceKind.Snapshot,
      null -> "Podcast import"
    }

/** One podcast's own settings: seconds to skip at each end and, if set, how to split it. */
@Serializable
data class PodcastTrim(
  val startSeconds: Int = 0,
  val endSeconds: Int = 0,
  /** Overrides the library's [Segmentation.split] for this podcast; null follows it. */
  val split: SplitMode? = null,
)

@Serializable
data class PodcastLibrary(
  val schema: Int = 1,
  val playlist: PlaylistSnapshot? = null,
  val source: PodcastSourceKind? = null,
  // The Pocket Casts list (Up Next, In progress or a playlist id) for a Pocket Casts source, or
  // the Libro.fm library or one book's ISBN for a Libro.fm source.
  val sourceList: String = "",
  val feedUrl: String = "",
  val feedLatest: Int = 3,
  // The rest of the source list past [feedLatest], in order: shown but not downloaded or synced,
  // and moved up into [playlist] as episodes there are archived.
  val upcoming: List<Episode> = emptyList(),
  // New releases added here to a source that can't take them (a Pocket Casts playlist), kept
  // across refreshes until archived.
  val added: List<Episode> = emptyList(),
  val config: Segmentation = Segmentation(),
  val manifests: List<Manifest> = emptyList(),
  val completions: List<Completion> = emptyList(),
  val episodeProgress: Map<String, EpisodeProgress> = emptyMap(),
  val podcastTrims: Map<String, PodcastTrim> = emptyMap(),
  val lastBackendSync: String = "Never",
  /**
   * A second service kept beside [source]: Libro.fm audiobooks beside Pocket Casts, or the reverse.
   * Its synced items sit in [playlist] after the main source's, told apart by [Episode.backend].
   */
  val second: SecondSource? = null,
) {
  fun validate() {
    require(schema == 1)
    config.validate()
    second?.let { second ->
      require(second.kind in PAIRED_SOURCES && second.kind != source) {
        "Unsupported second source"
      }
      require(second.latest in 1..MAX_FEED_EPISODES)
      second.upcoming.forEach(Episode::validate)
      require(second.upcoming.all { it.backend == second.backend })
    }
    episodeProgress.forEach { (key, value) ->
      require(key.isNotBlank() && value.positionMs >= 0 && value.updatedAtMs >= 0)
    }
    podcastTrims.forEach { (id, trim) ->
      require(id.isNotBlank() && trim.startSeconds in 0..3600 && trim.endSeconds in 0..3600)
    }
    require(feedUrl.isBlank() || feedUrl.startsWith("https://"))
    require(feedLatest in 1..MAX_FEED_EPISODES)
    playlist?.validate()
    manifests.forEach { manifest ->
      require(manifest.sections == segment(manifest.episode, manifest.config)) {
        "Invalid timeline manifest"
      }
    }
    completions.forEach {
      require(it.observedRevision.isNotBlank() && it.startMs >= 0 && it.endMs > it.startMs)
      require(
        it.sectionId == digest("${it.episodeKey}|${it.audioVersion}|${it.startMs}|${it.endMs}"),
      ) {
        "Invalid completion"
      }
    }
  }
}

/**
 * The services that can be kept together, one as [PodcastLibrary.source] and the other as
 * [PodcastLibrary.second]: both are signed in, so either refreshes on its own.
 */
val PAIRED_SOURCES =
  setOf(
    PodcastSourceKind.PocketCasts,
    PodcastSourceKind.LibroFm,
    PodcastSourceKind.Audiobookshelf,
    PodcastSourceKind.Subsonic,
    PodcastSourceKind.Jellyfin,
    PodcastSourceKind.Plex,
  )

/** The service kept beside the main source, and what it lists past its first [latest]. */
@Serializable
data class SecondSource(
  val kind: PodcastSourceKind,
  /** As [PodcastLibrary.sourceList]: the list, library, playlist or album id. */
  val list: String = "",
  /** The list's own name ("Up Next", "Your Libro.fm library"), for the podcast screen. */
  val name: String = "",
  val latest: Int = 1,
  val upcoming: List<Episode> = emptyList(),
) {
  /** The [Episode.backend] of its episodes, which is how they are told apart in the playlist. */
  val backend: String
    get() = sourceBackend(kind)
}

/** The [Episode.backend] a paired source's episodes carry. */
fun sourceBackend(kind: PodcastSourceKind): String =
  when (kind) {
    PodcastSourceKind.PocketCasts -> "pocket-casts"
    PodcastSourceKind.LibroFm -> LIBRO_FM_BACKEND
    PodcastSourceKind.Audiobookshelf -> AUDIOBOOKSHELF_BACKEND
    PodcastSourceKind.Subsonic -> SUBSONIC_BACKEND
    PodcastSourceKind.Jellyfin -> JELLYFIN_BACKEND
    PodcastSourceKind.Plex -> PLEX_BACKEND
    else -> throw PodcastProblem("${kind.title} can't be kept beside another service")
  }

/** Whether [episode] came from the [PodcastLibrary.second] source, not the main one. */
fun PodcastLibrary.fromSecond(episode: Episode): Boolean = second?.backend == episode.backend

/**
 * Everything listed from the sources: the synced [PodcastLibrary.playlist], then what's next from
 * the main source and from the second.
 */
val PodcastLibrary.allEpisodes: List<Episode>
  get() = playlist?.episodes.orEmpty() + upcoming + second?.upcoming.orEmpty()

/** A manually chosen episode position supersedes legacy per-section acknowledgements. */
fun episodePosition(episode: Episode, library: PodcastLibrary, config: Segmentation? = null): Long {
  val manual = library.episodeProgress[episode.key]
  return if (
    manual != null &&
      manual.audioVersion == episode.audioVersion &&
      manual.observedRevision == episode.revision
  ) {
    manual.positionMs.coerceIn(0, episode.durationMs)
  } else advancedPosition(episode, library.completions, config)
}

fun PodcastLibrary.configFor(episode: Episode): Segmentation {
  val trim = podcastTrims[episode.podcastId] ?: return config
  return config.copy(
    trimStartSeconds = trim.startSeconds,
    trimEndSeconds = trim.endSeconds,
    split = trim.split ?: config.splitMode,
  )
}

/**
 * Chapter starts from a Podcasting 2.0 chapter index (`{"chapters": [{"startTime": 0, …}]}`, in
 * seconds), leaving out chapters marked `"toc": false` and any outside the episode.
 */
fun podcastChapters(json: String, durationMs: Long): List<Long> = runCatching {
  (podcastJson.parseToJsonElement(json) as JsonObject)["chapters"]
    .let { it as? JsonArray }
    .orEmpty()
    .mapNotNull { node ->
      val chapter = node as? JsonObject ?: return@mapNotNull null
      if ((chapter["toc"] as? JsonPrimitive)?.content == "false") return@mapNotNull null
      (chapter["startTime"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.let {
        (it * 1000).toLong()
      }
    }
}
  .getOrDefault(emptyList())
  .let { chapterStarts(it, durationMs) }

/** Chapter starts as [Episode.chapterMs] keeps them: inside the episode, sorted, no duplicates. */
fun chapterStarts(starts: List<Long>, durationMs: Long): List<Long> =
  starts.filter { it in 1 until durationMs }.sorted().distinct()

@Serializable
data class LocalPodcastState(
  val library: PodcastLibrary = PodcastLibrary(),
  // These fields are device-local, never uploaded as cross-device readiness.
  val readySectionIds: Set<String> = emptySet(),
  val downloadedEpisodeKeys: Set<String> = emptySet(),
  val target: String = "",
  val copiedSectionIds: Set<String> = emptySet(),
  // Manifest recorded by the most recent successful copy, not a live headset playback report.
  val lastCopied: DeviceManifest? = null,
  val cloudUrl: String = "",
  val cloudKey: String = "",
  val cloudRevision: Long = 0,
  val cloudUserId: String = "",
  // Server and user only; the password is held in memory for the app session.
  val gpodder: GpodderAccount = GpodderAccount(),
  // Positions this device sent to the source, by episode key, for the status shown per episode.
  val sentPositions: Map<String, Long> = emptyMap(),
  val pocketCasts: PocketCastsSession = PocketCastsSession(),
  val libroFm: LibroFmSession = LibroFmSession(),
  val audiobookshelf: AudiobookshelfSession = AudiobookshelfSession(),
  val subsonic: SubsonicSession = SubsonicSession(),
  val jellyfin: JellyfinSession = JellyfinSession(),
  val plex: PlexSession = PlexSession(),
  // New episodes offered on Home to add to the source or dismiss, from Pocket Casts New Releases.
  val fresh: List<Episode> = emptyList(),
  val dismissedFresh: Set<String> = emptySet(),
  val showFresh: Boolean = true,
) {
  /** Fresh episodes still to decide on: not dismissed and not already in the source. */
  val freshToReview: List<Episode>
    get() {
      val inSource = library.allEpisodes.map { it.key }.toSet()
      return fresh.filter { it.key !in dismissedFresh && it.key !in inSource }
    }
}

/** Capability checks precede any authentication, download or write. */
data class BackendCapabilities(
  val selection: Boolean,
  val audio: Boolean,
  val positionWrites: Boolean,
  val explanation: String,
)

interface PodcastBackend {
  val id: String
  val capabilities: BackendCapabilities

  suspend fun playlists(): List<String>

  suspend fun snapshot(playlist: String): PlaylistSnapshot

  // Implementations MUST compare expectedRevision and deduplicate operationId server-side.
  suspend fun writePosition(
    episode: Episode,
    positionMs: Long,
    expectedRevision: String,
    operationId: String,
  ): Episode
}

object PocketCastsBackend : PodcastBackend {
  override val id = "pocket-casts"
  override val capabilities =
    BackendCapabilities(
      false,
      false,
      false,
      "Pocket Casts has no public API. Cadence reads account lists through its private API; a direct sign-in also supports explicit, conflict-checked position updates.",
    )

  override suspend fun playlists(): List<String> = error(capabilities.explanation)

  override suspend fun snapshot(playlist: String): PlaylistSnapshot =
    error(capabilities.explanation)

  override suspend fun writePosition(
    episode: Episode,
    positionMs: Long,
    expectedRevision: String,
    operationId: String,
  ): Episode = error(capabilities.explanation)
}

fun rssDurationMs(value: String): Long {
  val parts = value.split(':')
  require(parts.size in 1..3)
  val seconds =
    parts.fold(0.0) { total, part ->
      val number =
        requireNotNull(part.toDoubleOrNull()) {
          "Feed needs episode durations; use a snapshot for this feed"
        }
      require(number.isFinite() && number >= 0)
      total * 60 + number
    }
  require(seconds > 0 && seconds < 30 * 24 * 3600)
  return (seconds * 1000).toLong()
}

/** Raw `<item>` fields as written in the feed; [rssSnapshot] decides which are usable. */
data class RssItem(
  val guid: String,
  val title: String,
  val audioUrl: String,
  val duration: String,
  val length: String,
  val type: String,
  val summary: String = "",
  val transcriptUrl: String = "",
  val published: String = "",
  /** The item's `<podcast:chapters>` index, a JSON list of chapter start times. */
  val chaptersUrl: String = "",
)

data class RssFeed(val name: String, val items: List<RssItem>, val image: String = "")

data class RssImport(val snapshot: PlaylistSnapshot, val skipped: Int)

const val MAX_FEED_CHARS = 40_000_000

fun rssExtension(type: String): String =
  when (type.substringBefore(';').trim().lowercase()) {
    "audio/mp4",
    "audio/x-m4a",
    "audio/m4a",
    "audio/aac" -> "m4a"
    "audio/ogg" -> "ogg"
    "audio/opus" -> "opus"
    "audio/flac" -> "flac"
    "audio/wav",
    "audio/x-wav" -> "wav"
    else -> "mp3"
  }

/**
 * Keeps the newest [latest] usable items in feed order. Feeds publish newest first; items without
 * an HTTPS enclosure or a readable duration are skipped rather than failing the whole feed.
 */
fun rssSnapshot(url: String, feed: RssFeed, latest: Int): RssImport {
  require(latest in 1..MAX_FEED_EPISODES) { "Choose 1–$MAX_FEED_EPISODES episodes" }
  var skipped = 0
  val episodes = mutableListOf<Episode>()
  val seen = mutableSetOf<String>()
  for (item in feed.items) {
    if (episodes.size == latest) break
    val episode = runCatching {
      Episode(
          "rss",
          "$url#${item.guid.ifBlank { item.audioUrl }}",
          item.title.ifBlank { "Untitled episode" },
          item.audioUrl,
          rssDurationMs(item.duration),
          revision = "rss",
          audioVersion = digest(item.audioUrl + "|" + item.length),
          extension = rssExtension(item.type),
          podcastId = "feed:$url",
          podcastTitle = feed.name,
          summary = item.summary,
          transcriptUrl = item.transcriptUrl,
          chaptersUrl = item.chaptersUrl.takeIf { it.startsWith("https://") }.orEmpty(),
          published = item.published,
          artwork = feed.image.takeIf { it.startsWith("https://") }.orEmpty(),
        )
        .also { it.validate() }
    }
      .getOrNull()
    if (episode == null || !seen.add(episode.key)) skipped++ else episodes += episode
  }
  if (episodes.isEmpty())
    throw PodcastProblem(
      "No downloadable episodes found. Items need an HTTPS audio enclosure and an itunes:duration.",
    )
  val snapshot = PlaylistSnapshot(name = feed.name.ifBlank { "RSS podcast" }, episodes = episodes)
  snapshot.validate()
  return RssImport(snapshot, skipped)
}

const val MAX_FEED_EPISODES = 50

/**
 * A supported read-only backend for public downloadable podcast enclosures. RSS has no account
 * positions.
 */
class RssBackend(
  private val platform: PodcastPlatform,
  private val feedUrl: String,
  private val latest: Int,
) : PodcastBackend {
  override val id = "rss"
  override val capabilities =
    BackendCapabilities(true, true, false, "Public RSS enclosures; positions are local to Cadence")

  override suspend fun playlists() = listOf(feedUrl)

  override suspend fun snapshot(playlist: String): PlaylistSnapshot = read(playlist).snapshot

  suspend fun read(playlist: String = feedUrl): RssImport {
    require(playlist == feedUrl)
    return rssSnapshot(feedUrl, platform.rss(feedUrl), latest)
  }

  override suspend fun writePosition(
    episode: Episode,
    positionMs: Long,
    expectedRevision: String,
    operationId: String,
  ): Episode = error("RSS has no position write API")
}

@Serializable
data class DeviceEpisode(
  val backend: String,
  val episodeKey: String,
  val title: String,
  val audioVersion: String,
  val sections: List<Section>,
  val podcastTitle: String = "",
  val durationMs: Long? = null,
  val folder: String = "",
)

@Serializable data class DeviceManifest(val schema: Int = 1, val episodes: List<DeviceEpisode>)

fun deviceManifest(library: PodcastLibrary): DeviceManifest =
  DeviceManifest(
    episodes =
      library.manifests.map {
        DeviceEpisode(
          it.episode.backend,
          it.episode.key,
          it.episode.title,
          it.episode.audioVersion,
          it.sections,
          it.episode.podcastTitle,
          it.episode.durationMs,
          podcastFolder(it.episode),
        )
      },
  )

/** A stable, filesystem-safe show folder; source identifiers are never written to the device. */
fun podcastFolder(episode: Episode): String {
  val title = episode.podcastTitle.replace(Regex("[^a-zA-Z0-9]"), "_").take(36).trim('_')
  val identity = episode.podcastId.ifBlank { episode.podcastTitle }
  if (identity.isBlank()) return "Other_podcasts"
  return "${title.ifBlank { "Podcast" }}-${digest("${episode.backend}\u0000$identity").take(8)}"
}

/** Whether [name] follows Cadence's own audio naming, so a sync may remove it once it's stale. */
fun isCadenceAudioFile(name: String): Boolean = runCatching {
  validateAudioFileName(name)
}
  .isSuccess

/**
 * Where each of [sections] goes under `Cadence`, as "folder/name" ("name" at the top). A sync keeps
 * exactly these and removes any other Cadence audio file in folders it owns.
 */
fun podcastExportPaths(sections: List<Section>, folders: Map<String, String>): Set<String> =
  sections
    .map { section ->
      folders[section.fileName]?.let { "$it/${section.fileName}" } ?: section.fileName
    }
    .toSet()

/** Resolve only manifest-declared filenames; old manifests retain the flat export layout. */
fun podcastExportFolders(sections: List<Section>, manifest: String): Map<String, String> {
  val device =
    runCatching { podcastJson.decodeFromString<DeviceManifest>(manifest) }.getOrNull()
      ?: return emptyMap()
  require(device.schema == 1)
  val known = sections.associateBy { it.fileName }
  require(known.size == sections.size)
  val result = mutableMapOf<String, String>()
  for (episode in device.episodes) {
    if (episode.folder.isEmpty()) continue
    require(episode.folder.matches(Regex("[A-Za-z0-9_-]{1,50}")))
    for (section in episode.sections) {
      require(known[section.fileName] == section)
      require(result.put(section.fileName, episode.folder) == null)
    }
  }
  return result
}

/** How full the headphone storage is. */
data class StorageSpace(val totalBytes: Long, val freeBytes: Long) {
  val usedBytes: Long
    get() = totalBytes - freeBytes
}

data class PodcastWidgetSummary(val copied: String, val available: String)

fun podcastWidgetSummary(state: LocalPodcastState): PodcastWidgetSummary {
  fun minutes(ms: Long) = (ms + 59_999) / 60_000
  val copied = state.lastCopied
  val copiedSections = copied?.episodes.orEmpty().flatMap { it.sections }
  val revisions = state.library.manifests.associate { it.episode.key to it.episode.revision }
  val completions =
    state.library.completions
      .filter { revisions[it.episodeKey] == it.observedRevision }
      .map { it.sectionId }
      .toSet()
  val copiedText =
    if (copied == null) "Last copy: unknown"
    else {
      val marked =
        copied.episodes.count {
          val episode =
            state.library.playlist?.episodes?.firstOrNull { source -> source.key == it.episodeKey }
          if (episode != null && state.library.episodeProgress.containsKey(episode.key)) {
            episodePosition(episode, state.library) >= episode.durationMs
          } else
            it.sections.isNotEmpty() && it.sections.all { section -> section.id in completions }
        }
      "Last copy: ${copied.episodes.size} eps · ${minutes(copiedSections.sumOf { it.endMs - it.startMs })}m · $marked marked"
    }
  val episodes = state.library.playlist?.episodes.orEmpty()
  val pending =
    episodes
      .map { runCatching { segment(it, state.library.configFor(it)) }.getOrDefault(emptyList()) }
      .filter { it.isNotEmpty() }
  val sections = pending.flatten()
  val ready = state.readyForDevice()
  val availableText =
    if (episodes.isEmpty()) "Sync: no podcasts"
    else
      "${if (ready) "Ready" else "To prepare"}: ${pending.size} eps · ${minutes(sections.sumOf { it.endMs - it.startMs })}m"
  return PodcastWidgetSummary(copiedText, availableText)
}

/**
 * A failure safe to show as-is. [status] is the HTTP status when the server refused the request.
 */
class PodcastProblem(message: String, val status: Int = 0) : Exception(message)

fun validateAudioFileName(name: String) {
  require(
    name.matches(Regex("[a-zA-Z0-9_-]{1,60}-[0-9]{12}-[a-f0-9]{64}\\.(mp3|m4a|ogg|opus|flac|wav)")),
  ) {
    "Invalid podcast filename"
  }
}

/**
 * Every episode with audio left to hear is prepared. An episode added since the last preparation (a
 * refresh, or a new release added to the source) has no manifest yet, so it makes this false rather
 * than being left off the next copy.
 */
fun LocalPodcastState.readyForDevice(): Boolean {
  val sections = library.manifests.flatMap { it.sections }
  // Nothing left to copy is still worth a sync once something was copied: it deletes what left.
  if (sections.isEmpty() && lastCopied == null) return false
  if (sections.any { it.id !in readySectionIds }) return false
  val prepared = library.manifests.map { it.episode.key }.toSet()
  return library.playlist?.episodes.orEmpty().all { episode ->
    episode.key in prepared ||
      runCatching { segment(episode, library.configFor(episode)) }
        .getOrDefault(emptyList())
        .isEmpty()
  }
}

/**
 * Whether the headphones hold exactly the prepared sections: nothing to copy, nothing to delete.
 */
fun LocalPodcastState.upToDateOnDevice(): Boolean {
  val sections = library.manifests.flatMap { it.sections }.map { it.id }.toSet()
  val copied = lastCopied?.episodes.orEmpty().flatMap { it.sections }.map { it.id }.toSet()
  return readyForDevice() &&
    target.isNotBlank() &&
    sections.all { it in copiedSectionIds } &&
    (lastCopied == null || copied == sections)
}
