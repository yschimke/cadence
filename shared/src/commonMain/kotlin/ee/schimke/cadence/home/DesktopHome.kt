package ee.schimke.cadence.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ee.schimke.cadence.LibraryPane
import ee.schimke.cadence.datastore.proto.SyncSource
import ee.schimke.cadence.podcasts.Episode
import ee.schimke.cadence.podcasts.LocalPodcastState
import ee.schimke.cadence.podcasts.POCKET_CASTS_UP_NEXT
import ee.schimke.cadence.podcasts.PodcastSourceKind
import ee.schimke.cadence.podcasts.PodcastWorkUi
import ee.schimke.cadence.podcasts.StatusCardButton
import ee.schimke.cadence.podcasts.StorageSpace
import ee.schimke.cadence.podcasts.cloudSyncStatus
import ee.schimke.cadence.podcasts.episodePosition
import ee.schimke.cadence.podcasts.sourceBackend
import ee.schimke.cadence.podcasts.statusButtonIcon
import ee.schimke.cadence.sync.SourceSuggestion
import ee.schimke.cadence.sync.formatLastRefreshed
import kotlinx.coroutines.launch

/** Where an episode's audio is, for the desktop table's last column. */
enum class EpisodePlace(val label: String, val icon: ImageVector) {
  OnHeadphones("On headphones", Icons.Filled.Headphones),
  Downloaded("Downloaded", Icons.Filled.Computer),
  ToDownload("To download", Icons.Filled.CloudDownload),
  /** Past the episodes that sync: it moves up, and downloads, as earlier ones are archived. */
  Later("Later", Icons.Filled.Schedule),
}

/** The last copy decides what the headphones hold; an episode whose audio changed since isn't. */
fun LocalPodcastState.placeOf(episode: Episode): EpisodePlace =
  when {
    lastCopied?.episodes.orEmpty().any {
      it.episodeKey == episode.key && it.audioVersion == episode.audioVersion
    } -> EpisodePlace.OnHeadphones
    episode.key in downloadedEpisodeKeys -> EpisodePlace.Downloaded
    library.playlist?.episodes.orEmpty().none { it.key == episode.key } -> EpisodePlace.Later
    else -> EpisodePlace.ToDownload
  }

/** "1 h 2 min", rounded up so the last seconds never read as nothing left. */
fun durationLabel(ms: Long): String {
  val minutes = (ms + 59_999) / 60_000
  return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}

/** The drive's own name from where it is mounted: `/media/me/SWIM PRO` is "SWIM PRO". */
fun volumeName(target: String): String? =
  target.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifBlank { null }

/** What the headphones panel says under its headline, in desktop words. */
internal fun desktopStepDetail(step: HeadphoneSyncStep, ejectable: Boolean): String =
  when (step) {
    HeadphoneSyncStep.NoSource -> "Add podcasts, audiobooks or a folder to get started."
    HeadphoneSyncStep.PlugInToSetUp -> "Connect them by USB once to choose their drive."
    HeadphoneSyncStep.ChooseStorage -> "Pick the whole headphone drive, not a folder on it."
    is HeadphoneSyncStep.Prepare ->
      if (step.pluggedIn) "New episodes sync as soon as they're ready."
      else "Get the new episodes ready now, then plug in to sync."
    is HeadphoneSyncStep.ReadyToCopy ->
      if (step.pluggedIn) "This computer has changes your headphones don't."
      else "This computer has changes waiting for your headphones."
    is HeadphoneSyncStep.UpToDate ->
      when {
        !step.pluggedIn -> "Your headphones have everything from the last sync."
        ejectable -> "Eject before you unplug them."
        else -> "Eject them in your file manager before you unplug."
      }
    is HeadphoneSyncStep.Folders ->
      if (step.pluggedIn) "Your folders are ready to copy." else "Your folders copy over USB."
  }

/** The panel's buttons: what the step needs, with Eject there whenever ejecting is possible. */
internal fun panelButtons(
  buttons: List<StatusCardButton>,
  ejectable: Boolean,
): List<StatusCardButton> =
  buttons.filter { it.id != "eject" } +
    if (ejectable) listOf(StatusCardButton("eject", "Eject")) else emptyList()

private val RowShape = RoundedCornerShape(8.dp)
private val PanelWidth = 264.dp

/** Below this, the headphones panel moves above the table so the episode titles keep their room. */
private val WideEnoughForPanel = 720.dp

/**
 * Home for a desktop window: the [pane] picked in the sidebar as a table, with the headphones
 * beside it. Phones and the browser use [HomeContent]; both take the same state and actions.
 */
@Composable
fun DesktopHomeContent(
  pane: LibraryPane,
  state: HomeViewModel.UiState,
  podcasts: LocalPodcastState,
  actions: HomeActions,
  headphonesConnected: Boolean,
  modifier: Modifier = Modifier,
  storage: StorageSpace? = null,
  canRefreshPodcasts: Boolean = false,
  canArchive: Boolean = false,
  canAddFresh: Boolean = false,
  podcastBusy: Boolean = false,
  podcastWork: PodcastWorkUi = PodcastWorkUi(),
  loading: Boolean = false,
  suggestions: List<SourceSuggestion> = emptyList(),
  snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
  val playlist = podcasts.library.playlist
  var opened by remember { mutableStateOf<EpisodeInfo?>(null) }
  opened?.let { info ->
    EpisodeSheet(
      info,
      loadDetails = actions.onLoadDetails,
      onOpenPodcasts = {
        opened = null
        actions.onOpenPodcasts()
      },
      onDismiss = { opened = null },
    )
  }
  Box(modifier) {
    when {
      playlist == null && state.sources.isEmpty() ->
        if (!loading)
          Box(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            contentAlignment = Alignment.TopCenter,
          ) {
            Box(Modifier.widthIn(max = 640.dp)) { WelcomeCard(suggestions, actions) }
          }
      else -> {
        val table: @Composable (Modifier) -> Unit = { tableModifier ->
          Column(tableModifier) {
            when (pane) {
              LibraryPane.Playlist ->
                PlaylistPane(podcasts, canRefreshPodcasts, canArchive, podcastWork, actions) {
                  opened = it
                }
              LibraryPane.NewReleases ->
                NewReleasesPane(podcasts, canAddFresh, actions) { opened = it }
              is LibraryPane.Folder ->
                state.sources
                  .firstOrNull { it.id == pane.id }
                  ?.let { FolderPane(it, state, actions) }
            }
          }
        }
        val panel: @Composable (Boolean) -> Unit = { compact ->
          HeadphonesPanel(
            state,
            podcasts,
            headphonesConnected,
            storage,
            canRefreshPodcasts,
            podcastBusy,
            podcastWork,
            actions,
            compact,
          )
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
          if (maxWidth >= WideEnoughForPanel)
            Row(Modifier.fillMaxSize()) {
              table(Modifier.weight(1f).fillMaxHeight())
              VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
              panel(false)
            }
          else
            Column(Modifier.fillMaxSize()) {
              panel(true)
              table(Modifier.weight(1f).fillMaxWidth())
            }
        }
      }
    }
    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
  }
}

@Composable
private fun PlaylistPane(
  podcasts: LocalPodcastState,
  canRefresh: Boolean,
  canArchive: Boolean,
  work: PodcastWorkUi,
  actions: HomeActions,
  onOpen: (EpisodeInfo) -> Unit,
) {
  val library = podcasts.library
  val playlist = library.playlist ?: return
  val cloud = cloudSyncStatus(podcasts, canRefresh, work.supportsDownload, busy = work.active)
  var query by rememberSaveable { mutableStateOf("") }
  val left = playlist.episodes.sumOf { it.durationMs - episodePosition(it, library) }
  PaneHeader(
    title =
      listOfNotNull(
          playlist.name,
          library.second?.let { second -> second.name.ifBlank { null } },
        )
        .joinToString(" + "),
    detail =
      listOf(
          count(playlist.episodes.size, "episode"),
          "${durationLabel(left)} left",
          "checked ${cloud.checked.removePrefix("Last checked: ")}",
        )
        .joinToString(" · "),
    query = query,
    onQuery = { query = it },
  ) {
    PaneButton("Options", Icons.Filled.Tune, onClick = actions.onOpenPodcasts)
    if (canRefresh)
      PaneButton(
        "Refresh",
        Icons.Filled.Refresh,
        enabled = cloud.canRefresh,
        onClick = work.refresh,
      )
  }
  EpisodeTableHeader(archive = canArchive)
  val upcoming = library.upcoming + library.second?.upcoming.orEmpty()
  val shown = playlist.episodes.filter { it.matches(query) }
  val later = upcoming.filter { it.matches(query) }
  LazyColumn(
    Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 24.dp),
  ) {
    fun rows(episodes: List<Episode>, status: String) =
      items(episodes, key = { it.key }, contentType = { "episode" }) { episode ->
        val position = episodePosition(episode, library)
        val place = podcasts.placeOf(episode)
        EpisodeTableRow(
          episode,
          position,
          place,
          archiveColumn = canArchive,
          onArchive =
            if (canArchive && episode.backend == sourceBackend(PodcastSourceKind.PocketCasts)) {
              { actions.onArchiveEpisode(episode.key) }
            } else null,
          onClick = {
            onOpen(
              EpisodeInfo(
                episode,
                position,
                downloaded = episode.key in podcasts.downloadedEpisodeKeys,
                status = "$status ${playlist.name}",
              ),
            )
          },
        )
      }
    if (shown.isEmpty() && later.isEmpty())
      item {
        EmptyPane(if (query.isBlank()) "Nothing here yet." else "Nothing matches \"$query\".")
      }
    rows(shown, "In")
    if (later.isNotEmpty()) {
      item(key = "later") {
        Text(
          "Next" + if (canArchive) " · moves up as you archive" else "",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier =
            Modifier.padding(start = 12.dp, top = 16.dp, bottom = 6.dp).semantics { heading() },
        )
      }
      rows(later, "Next in")
    }
  }
}

private fun Episode.matches(query: String): Boolean =
  query.isBlank() ||
    title.contains(query.trim(), ignoreCase = true) ||
    podcastTitle.contains(query.trim(), ignoreCase = true)

private val TimeColumn = 104.dp
private val PlaceColumn = 124.dp
private val ArchiveColumn = 32.dp

@Composable
private fun EpisodeTableHeader(archive: Boolean) {
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(28.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    ColumnLabel("Episode", Modifier.weight(1f))
    ColumnLabel("Time left", Modifier.width(TimeColumn))
    ColumnLabel("Where it is", Modifier.width(PlaceColumn))
    if (archive) Spacer(Modifier.width(ArchiveColumn))
  }
  HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}

@Composable
private fun ColumnLabel(text: String, modifier: Modifier = Modifier) {
  Text(
    text,
    modifier,
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

@Composable
private fun EpisodeTableRow(
  episode: Episode,
  position: Long,
  place: EpisodePlace,
  archiveColumn: Boolean,
  onArchive: (suspend () -> Boolean)?,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  TableRow(onClick) {
    PodcastArtwork(episode, size = 36.dp)
    TitleAndDetail(episode.title, episode.podcastTitle, Modifier.weight(1f))
    Column(Modifier.width(TimeColumn), verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Text(
        durationLabel(episode.durationMs - position),
        style = MaterialTheme.typography.bodySmall,
      )
      if (position > 0) Meter(position.toFloat() / episode.durationMs, Modifier.width(84.dp))
    }
    val tint = if (place == EpisodePlace.OnHeadphones) colors.primary else colors.onSurfaceVariant
    Row(
      Modifier.width(PlaceColumn),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(place.icon, contentDescription = null, Modifier.size(16.dp), tint = tint)
      Text(place.label, style = MaterialTheme.typography.bodySmall, color = tint, maxLines = 1)
    }
    if (onArchive != null)
      RowAction(Icons.Filled.Archive, "Archive ${episode.title}", "Archive", onArchive)
    else if (archiveColumn) Spacer(Modifier.width(ArchiveColumn))
  }
}

/** How much of something is used or played: a plain bar, unlike a running task's progress. */
@Composable
private fun Meter(fraction: Float, modifier: Modifier) {
  LinearProgressIndicator(
    progress = { fraction.coerceIn(0f, 1f) },
    modifier = modifier,
    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    gapSize = 0.dp,
    drawStopIndicator = {},
  )
}

@Composable
private fun NewReleasesPane(
  podcasts: LocalPodcastState,
  canAddFresh: Boolean,
  actions: HomeActions,
  onOpen: (EpisodeInfo) -> Unit,
) {
  val fresh = podcasts.freshToReview
  val addTo =
    if (!canAddFresh) null
    else if (podcasts.library.sourceList == POCKET_CASTS_UP_NEXT) "Up Next"
    else podcasts.library.playlist?.name
  var query by rememberSaveable { mutableStateOf("") }
  PaneHeader(
    "New releases",
    "${count(fresh.size, "episode")} from your subscriptions",
    query,
    { query = it },
  )
  HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
  LazyColumn(
    Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 24.dp),
  ) {
    items(fresh.filter { it.matches(query) }, key = { it.key }) { episode ->
      TableRow({ onOpen(EpisodeInfo(episode, status = "New release")) }) {
        PodcastArtwork(episode, size = 36.dp)
        TitleAndDetail(
          episode.title,
          listOf(episode.podcastTitle, episode.published.take(10))
            .filter { it.isNotBlank() }
            .joinToString(" · "),
          Modifier.weight(1f),
        )
        Text(durationLabel(episode.durationMs), style = MaterialTheme.typography.bodySmall)
        if (addTo != null)
          RowAction(
            Icons.AutoMirrored.Filled.PlaylistAdd,
            "Add ${episode.title} to $addTo",
            "Add to $addTo",
          ) {
            actions.onAddFresh(episode.key)
          }
        RowAction(Icons.Filled.VisibilityOff, "Dismiss ${episode.title}", "Dismiss") {
          actions.onDismissFresh(episode.key)
        }
      }
    }
  }
}

@Composable
private fun FolderPane(source: SyncSource, state: HomeViewModel.UiState, actions: HomeActions) {
  val profile = state.profileFor(source)
  val contents = state.contents[source.id] ?: HomeViewModel.SourceContents(loading = true)
  val refreshing = state.refresh.running && state.refresh.profileId == profile?.id
  var query by rememberSaveable(source.id) { mutableStateOf("") }
  PaneHeader(
    source.name,
    when {
      contents.error != null -> contents.error
      contents.loading && contents.items.isEmpty() -> "Reading…"
      refreshing -> "Staging for headphones…"
      else ->
        listOfNotNull(
            count(contents.items.size, "file"),
            formatSize(contents.items.sumOf { it.sizeBytes }),
            profile
              ?.last_refreshed_at
              ?.takeIf { it.isNotBlank() }
              ?.let { "staged ${formatLastRefreshed(it)}" },
          )
          .joinToString(" · ")
    },
    query,
    { query = it },
  ) {
    if (profile != null)
      PaneButton("Refresh", Icons.Filled.Refresh, enabled = !refreshing) {
        actions.onRefreshFolder(profile.id)
      }
  }
  HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
  if (refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
  LazyColumn(
    Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 24.dp),
  ) {
    items(contents.items.filter { it.displayName.contains(query.trim(), ignoreCase = true) }) { item
      ->
      TableRow(onClick = null) {
        Icon(
          Icons.AutoMirrored.Filled.InsertDriveFile,
          contentDescription = null,
          Modifier.size(20.dp),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TitleAndDetail(
          item.displayName,
          item.relativePath.substringBeforeLast('/', ""),
          Modifier.weight(1f),
        )
        Text(formatSize(item.sizeBytes), style = MaterialTheme.typography.bodySmall)
      }
    }
  }
}

@Composable
private fun TableRow(onClick: (() -> Unit)?, content: @Composable RowScope.() -> Unit) {
  Row(
    Modifier.fillMaxWidth()
      .clip(RowShape)
      .then(
        if (onClick != null) Modifier.clickable(onClickLabel = "Episode details", onClick = onClick)
        else Modifier,
      )
      .heightIn(min = 52.dp)
      .padding(horizontal = 12.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
    content = content,
  )
}

@Composable
private fun TitleAndDetail(title: String, detail: String, modifier: Modifier) {
  Column(modifier) {
    Text(
      title,
      style = MaterialTheme.typography.titleSmall,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (detail.isNotBlank())
      Text(
        detail,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
  }
}

/** An action on one row, off while it runs so a second click can't repeat it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RowAction(
  icon: ImageVector,
  description: String,
  tooltip: String,
  run: suspend () -> Boolean,
) {
  val scope = rememberCoroutineScope()
  var running by remember { mutableStateOf(false) }
  TooltipBox(
    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
    tooltip = { PlainTooltip { Text(tooltip) } },
    state = rememberTooltipState(),
  ) {
    IconButton(
      enabled = !running,
      onClick = {
        running = true
        scope.launch {
          try {
            run()
          } finally {
            running = false
          }
        }
      },
      modifier = Modifier.size(ArchiveColumn),
    ) {
      Icon(
        icon,
        contentDescription = description,
        Modifier.size(18.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun EmptyPane(text: String) {
  Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(12.dp),
  )
}

@Composable
private fun PaneHeader(
  title: String,
  detail: String,
  query: String,
  onQuery: (String) -> Unit,
  actions: @Composable () -> Unit = {},
) {
  Row(
    Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f)) {
      Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() },
      )
      Text(
        detail,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    SearchField(query, onQuery)
    actions()
  }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit) {
  val colors = MaterialTheme.colorScheme
  BasicTextField(
    query,
    onQuery,
    singleLine = true,
    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
    cursorBrush = SolidColor(colors.primary),
    modifier = Modifier.width(150.dp).semantics { contentDescription = "Search this list" },
  ) { field ->
    Row(
      Modifier.height(32.dp)
        .background(colors.surfaceContainerHigh, RowShape)
        .padding(horizontal = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        Icons.Filled.Search,
        contentDescription = null,
        Modifier.size(16.dp),
        tint = colors.onSurfaceVariant,
      )
      Box(Modifier.weight(1f)) {
        if (query.isEmpty())
          Text(
            "Search",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
          )
        field()
      }
      if (query.isNotEmpty())
        Icon(
          Icons.Filled.Close,
          contentDescription = "Clear search",
          Modifier.size(16.dp).clickable { onQuery("") },
          tint = colors.onSurfaceVariant,
        )
    }
  }
}

@Composable
private fun PaneButton(
  label: String,
  icon: ImageVector?,
  modifier: Modifier = Modifier,
  primary: Boolean = false,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  val content: @Composable RowScope.() -> Unit = {
    if (icon != null) {
      Icon(icon, contentDescription = null, Modifier.size(16.dp))
      Spacer(Modifier.width(8.dp))
    }
    Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
  }
  val padding = PaddingValues(horizontal = 12.dp)
  if (primary)
    Button(
      onClick,
      modifier.height(32.dp),
      enabled,
      RowShape,
      contentPadding = padding,
      content = content,
    )
  else
    OutlinedButton(
      onClick,
      modifier.height(32.dp),
      enabled,
      RowShape,
      contentPadding = padding,
      content = content,
    )
}

/** The headphones: what is on them, what the next sync changes, and the buttons for both. */
@Composable
private fun HeadphonesPanel(
  state: HomeViewModel.UiState,
  podcasts: LocalPodcastState,
  connected: Boolean,
  storage: StorageSpace?,
  canRefresh: Boolean,
  busy: Boolean,
  work: PodcastWorkUi,
  actions: HomeActions,
  /** A strip above the table, for a window too narrow to hold a column. */
  compact: Boolean,
) {
  val step = headphoneSyncStep(podcasts, state.sources.isNotEmpty(), connected)
  val cloud = cloudSyncStatus(podcasts, canRefresh, work.supportsDownload, busy = work.active)
  val copying = busy && !work.active
  val working = work.active || copying
  val ejectable = actions.onEjectUsb != null
  // Nothing to click while a task runs: ejecting or syncing again would cut off its files.
  val buttons =
    if (working) emptyList()
    else
      panelButtons(
        statusButtons(step, cloud, ejectable, connected && state.sources.isNotEmpty()),
        ejectable,
      )
  fun act(id: String) {
    when (id) {
      "add" -> actions.onManageSources()
      "storage" -> actions.onChooseHeadphoneStorage()
      "download" -> work.download()
      "process" -> actions.onPreparePodcasts()
      "sync",
      "sync-again" -> actions.onSyncPodcasts()
      "eject" -> actions.onEjectUsb?.invoke()
      "folders" -> actions.onCopyToHeadphones()
    }
  }
  val headline =
    if (working) work.status ?: if (copying) "Syncing…" else "Working…"
    else syncHeadline(step, cloud)
  val colors = MaterialTheme.colorScheme
  val status: @Composable () -> Unit = {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        headline,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.semantics { if (working) liveRegion = LiveRegionMode.Polite },
      )
      if (working) {
        val fraction = work.fraction
        if (fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else
          LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
          )
      } else
        Text(
          desktopStepDetail(step, ejectable),
          style = MaterialTheme.typography.bodySmall,
          color = colors.onSurfaceVariant,
        )
    }
  }
  if (compact) {
    Surface(color = colors.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(Modifier.weight(1f)) { status() }
          buttons.forEach {
            PaneButton(it.label, statusButtonIcon(it.id), primary = it.primary) { act(it.id) }
          }
        }
        if (!working) work.error?.let { WorkError(it, work) }
      }
    }
    return
  }
  // The deep brand blues in both themes: the accents are pale in the dark one.
  val dark = colors.surface.luminance() < 0.5f
  val tile =
    if (dark) listOf(colors.primaryContainer, colors.tertiaryContainer)
    else listOf(colors.primary, colors.tertiary)
  Surface(color = colors.surfaceContainerLow) {
    Column(
      Modifier.width(PanelWidth)
        .fillMaxHeight()
        .verticalScroll(rememberScrollState())
        .padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Box(
        Modifier.fillMaxWidth()
          .height(120.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(
            if (connected) Brush.linearGradient(tile)
            else SolidColor(colors.surfaceContainerHighest),
          ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          Icons.Filled.Headphones,
          contentDescription = null,
          Modifier.size(56.dp),
          tint = if (connected) Color.White else colors.onSurfaceVariant,
        )
      }
      Column {
        Text(
          volumeName(podcasts.target) ?: "Headphones",
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.semantics { heading() },
        )
        Text(
          if (connected) "Connected by USB" else "Not connected",
          style = MaterialTheme.typography.bodySmall,
          color = colors.onSurfaceVariant,
        )
      }
      if (connected && storage != null && storage.totalBytes > 0)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Meter(storage.usedBytes.toFloat() / storage.totalBytes, Modifier.fillMaxWidth())
          Text(
            "${formatSize(storage.usedBytes)} of ${formatSize(storage.totalBytes)} used",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
          )
        }
      status()
      val changes =
        if (step is HeadphoneSyncStep.ReadyToCopy && !copying) headphoneSyncChanges(podcasts)
        else emptyList()
      if (changes.isNotEmpty()) NextSync(changes)
      buttons.forEach {
        PaneButton(
          it.label,
          statusButtonIcon(it.id),
          Modifier.fillMaxWidth(),
          primary = it.primary,
        ) {
          act(it.id)
        }
      }
      if (!working) work.error?.let { WorkError(it, work) }
    }
  }
}

private const val CHANGES_SHOWN = 5

@Composable
private fun NextSync(changes: List<HeadphoneSyncChange>) {
  val colors = MaterialTheme.colorScheme
  var expanded by rememberSaveable { mutableStateOf(false) }
  Column(
    Modifier.fillMaxWidth()
      .background(colors.surfaceContainerHigh, RoundedCornerShape(10.dp))
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      "Next sync · ${changes.summary()}",
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
    )
    (if (expanded) changes else changes.take(CHANGES_SHOWN)).forEach { change ->
      val (mark, word, tint) =
        when (change.kind) {
          HeadphoneSyncChange.Kind.Add -> Triple("+", "Adds", colors.primary)
          HeadphoneSyncChange.Kind.Update -> Triple("↻", "Updates", colors.primary)
          HeadphoneSyncChange.Kind.Remove -> Triple("−", "Removes", colors.secondary)
        }
      Row(
        Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          mark,
          Modifier.width(12.dp).semantics { contentDescription = word },
          style = MaterialTheme.typography.bodySmall,
          color = tint,
        )
        Text(
          change.title,
          style = MaterialTheme.typography.bodySmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    if (changes.size > CHANGES_SHOWN)
      TextButton(onClick = { expanded = !expanded }) {
        Text(if (expanded) "Show fewer" else "Show all ${changes.size}")
      }
  }
}
