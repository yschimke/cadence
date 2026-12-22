@file:Suppress("RestrictedApi")

package ee.schimke.cadence.wear.widgets

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhonelinkErase
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Sync
import androidx.compose.remote.creation.compose.action.RemoteAction
import androidx.compose.remote.creation.compose.action.rememberPendingIntentAction
import androidx.compose.remote.creation.compose.capture.toRemoteImageVector
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.layout.RemoteRow
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.RemoteRole
import androidx.compose.remote.creation.compose.modifier.background
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.clip
import androidx.compose.remote.creation.compose.modifier.contentDescription
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.fillMaxWidth
import androidx.compose.remote.creation.compose.modifier.height
import androidx.compose.remote.creation.compose.modifier.padding
import androidx.compose.remote.creation.compose.modifier.semantics
import androidx.compose.remote.creation.compose.modifier.size
import androidx.compose.remote.creation.compose.shapes.RemoteCircleShape
import androidx.compose.remote.creation.compose.shapes.RemoteRoundedCornerShape
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.RemoteDp
import androidx.compose.remote.creation.compose.state.rb
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.remote.creation.compose.text.RemoteTextAlign
import androidx.compose.remote.creation.compose.text.RemoteTextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.glance.wear.AssociateWithGlanceWearWidget
import androidx.glance.wear.GlanceWearWidget
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.WearWidgetBrush
import androidx.glance.wear.WearWidgetDocument
import androidx.glance.wear.color
import androidx.glance.wear.core.ContainerInfo
import androidx.glance.wear.core.WearWidgetParams
import androidx.glance.wear.core.WidgetInstanceId
import androidx.glance.wear.tooling.preview.RectangularAllWidgetPreviewParams
import androidx.glance.wear.tooling.preview.RoundAllWidgetPreviewParams
import androidx.glance.wear.tooling.preview.SquircleAllWidgetPreviewParams
import androidx.glance.wear.tooling.preview.WearWidgetPreview
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.remote.material3.RemoteButton
import androidx.wear.compose.remote.material3.RemoteButtonDefaults
import androidx.wear.compose.remote.material3.RemoteCircularProgressIndicator
import androidx.wear.compose.remote.material3.RemoteIcon
import androidx.wear.compose.remote.material3.RemoteIconButton
import androidx.wear.compose.remote.material3.RemoteIconButtonDefaults
import androidx.wear.compose.remote.material3.RemoteMaterialTheme
import androidx.wear.compose.remote.material3.RemoteProgressIndicatorDefaults
import androidx.wear.compose.remote.material3.RemoteText
import ee.schimke.cadence.swim.LaneColors
import ee.schimke.cadence.swim.SwimLap
import ee.schimke.cadence.swim.WaterColors
import ee.schimke.cadence.swim.androidx.LocalSwimClock
import ee.schimke.cadence.swim.androidx.SwimClockAt
import ee.schimke.cadence.swim.androidx.SwimLaneProgress
import ee.schimke.cadence.swim.androidx.WaterBackground
import ee.schimke.cadence.swim.rememberPreviewSeconds
import ee.schimke.cadence.wear.CompanionSyncStatus
import ee.schimke.cadence.wear.HeadsetAction
import ee.schimke.cadence.wear.HeadsetAudioStorage
import ee.schimke.cadence.wear.HeadsetMedia
import ee.schimke.cadence.wear.HeadsetSnapshot
import ee.schimke.cadence.wear.LocalAudioTrack
import ee.schimke.cadence.wear.SyncedPodcastTrack
import ee.schimke.cadence.wear.WearCompanionServices
import ee.schimke.composeai.preview.AnimatedPreview
import ee.schimke.rcsp.RcspCapabilities
import ee.schimke.rcsp.RcspCommand
import ee.schimke.rcsp.WorkingMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * A real Wear Widget, not a Tile: it is served by [GlanceWearWidgetService] and rendered by the
 * system from a Remote Compose document. The host owns its masking and safe insets.
 */
class ModeAndControlsWearWidget : GlanceWearWidget() {
  override suspend fun provideWidgetData(context: Context, params: WearWidgetParams) =
    nowPlayingDocument(params) {
      ModeAndControlsWidgetContent(
        snapshot = WearCompanionServices.gateway(context).snapshot.value,
        params = params,
        fontScale = context.resources.configuration.fontScale,
      )
    }
}

/**
 * The large now playing widget draws edge to edge, so its swimming lane can run past the padding.
 * Everything else in [ModeAndControlsWidgetContent] adds the padding itself.
 */
private fun nowPlayingDocument(
  params: WearWidgetParams,
  content: @Composable @RemoteComposable () -> Unit,
) =
  WearWidgetDocument(
    edgeToEdge = !params.isCompact,
    background = {
      RemoteBox(RemoteModifier.fillMaxSize().background(WidgetColors.background.rc))
    },
  ) {
    RemoteMaterialTheme { content() }
  }

@AssociateWithGlanceWearWidget(ModeAndControlsWearWidget::class)
class ModeAndControlsWearWidgetService : GlanceWearWidgetService() {
  override val widget = ModeAndControlsWearWidget()
}

class LocalAudioPlaylistWearWidget : GlanceWearWidget() {
  override suspend fun provideWidgetData(
    context: Context,
    params: WearWidgetParams,
  ): WearWidgetDocument {
    val snapshot = WearCompanionServices.gateway(context).snapshot.value
    return WearWidgetDocument(
      background = WearWidgetBrush.color(playlistBackground(snapshot, params.isCompact).rc),
    ) {
      RemoteMaterialTheme { PlaylistWidget(snapshot, params.isCompact) }
    }
  }
}

@Composable
@RemoteComposable
private fun PlaylistWidget(snapshot: HeadsetSnapshot, compact: Boolean) {
  if (compact) CompactPlaylistWidgetContent(snapshot)
  else LocalAudioPlaylistWidgetContent(snapshot, itemLimit = 2)
}

@AssociateWithGlanceWearWidget(LocalAudioPlaylistWearWidget::class)
class LocalAudioPlaylistWearWidgetService : GlanceWearWidgetService() {
  override val widget = LocalAudioPlaylistWearWidget()
}

class SyncStatusWearWidget : GlanceWearWidget() {
  override suspend fun provideWidgetData(context: Context, params: WearWidgetParams) =
    WearWidgetDocument(background = WearWidgetBrush.color(WidgetColors.background.rc)) {
      RemoteMaterialTheme {
        SyncStatusWidgetContent(
          snapshot = WearCompanionServices.gateway(context).snapshot.value,
          compact = params.containerType == ContainerInfo.CONTAINER_TYPE_SMALL,
        )
      }
    }
}

@AssociateWithGlanceWearWidget(SyncStatusWearWidget::class)
class SyncStatusWearWidgetService : GlanceWearWidgetService() {
  override val widget = SyncStatusWearWidget()
}

/**
 * Now playing: the current episode and transport controls, nothing else. The small size is a single
 * row (play/pause beside the episode title); large adds the podcast name, a swimming lane for the
 * track's progress (track N is lap N, so odd tracks swim one way and even tracks swim back) and
 * full previous/play/next controls. The play button is a pool that ripples while audio plays. Mode
 * switching and settings live in the app, not on the widget.
 */
@Composable
@RemoteComposable
private fun ModeAndControlsWidgetContent(
  snapshot: HeadsetSnapshot,
  params: WearWidgetParams,
  fontScale: Float = 1f,
) {
  val compact = params.isCompact
  val colors = RemoteMaterialTheme.colorScheme
  val playing = snapshot.media?.playing == true
  // Both candidates are source-to-storage records. Do not substitute an MP3 filename or Android
  // media-session metadata here: neither identifies the episode synced onto OpenSwim Pro.
  val currentTrack =
    snapshot.media?.podcast ?: snapshot.localAudio.firstOrNull { it.playing }?.podcast
  val episode = currentTrack?.episodeTitle ?: "Nothing playing"
  if (compact) {
    RemoteRow(
      modifier =
        RemoteModifier.fillMaxSize().semantics { contentDescription = "Now playing, $episode".rs },
      horizontalArrangement =
        RemoteArrangement.spacedBy(10.rdp, RemoteAlignment.CenterHorizontally),
      verticalAlignment = RemoteAlignment.CenterVertically,
    ) {
      TransportButton(
        action = widgetAction(if (playing) WidgetAction.Pause else WidgetAction.Play),
        icon = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
        label = if (playing) "Pause" else "Play",
        enabled = snapshot.isSupported(if (playing) RcspCommand.Pause else RcspCommand.Play),
        primary = true,
        compact = true,
        rippling = playing,
      )
      RemoteText(
        text = episode.rs,
        modifier = RemoteModifier.weight(1f.rf),
        style = RemoteMaterialTheme.typography.titleSmall,
        color = if (currentTrack == null) colors.onSurfaceVariant else colors.onSurface,
        maxLines = 2,
        overflow = RemoteTextOverflow.Ellipsis,
      )
    }
    return
  }
  val lap = snapshot.nowPlayingLap
  val layout =
    NowPlayingLayout.of(
      slot =
        NowPlayingLayout.Slot(
          width = params.widthDp,
          height = params.heightDp,
          horizontalPadding = params.horizontalPaddingDp,
          verticalPadding = params.verticalPaddingDp,
          cornerRadius = params.cornerRadiusDp,
        ),
      fontScale = fontScale,
      hasLane = currentTrack != null && lap != null,
    )
  RemoteColumn(
    modifier =
      RemoteModifier.fillMaxSize().padding(vertical = params.verticalPaddingDp.rdp).semantics {
        contentDescription = "Now playing, $episode".rs
      },
    verticalArrangement =
      RemoteArrangement.spacedBy(layout.gap.rdp, RemoteAlignment.CenterVertically),
    horizontalAlignment = RemoteAlignment.CenterHorizontally,
  ) {
    // Centred text fills the width, or the watch's renderer cuts it off: see the sync widget.
    RemoteColumn(
      modifier = RemoteModifier.fillMaxWidth().padding(horizontal = params.horizontalPaddingDp.rdp),
      horizontalAlignment = RemoteAlignment.CenterHorizontally,
    ) {
      RemoteText(
        text = episode.rs,
        modifier = RemoteModifier.fillMaxWidth(),
        style = RemoteMaterialTheme.typography.titleMedium,
        color = if (currentTrack == null) colors.onSurfaceVariant else colors.onSurface,
        textAlign = RemoteTextAlign.Center,
        maxLines = 1,
        overflow = RemoteTextOverflow.Ellipsis,
      )
      if (layout.showPodcast && currentTrack != null) {
        RemoteText(
          text = currentTrack.podcastTitle.rs,
          modifier = RemoteModifier.fillMaxWidth(),
          style = RemoteMaterialTheme.typography.bodySmall,
          color = colors.onSurfaceVariant,
          textAlign = RemoteTextAlign.Center,
          maxLines = 1,
          overflow = RemoteTextOverflow.Ellipsis,
        )
      }
    }
    if (layout.laneHeight != null && lap != null) {
      RemoteBox(RemoteModifier.fillMaxWidth().padding(horizontal = layout.laneMargin.rdp)) {
        SwimLaneProgress(
          lap = lap,
          modifier =
            RemoteModifier.fillMaxWidth()
              .height(layout.laneHeight.rdp)
              .clip(RemoteRoundedCornerShape((layout.laneHeight / 2).rdp))
              .semantics { contentDescription = lap.description.rs },
          colors = LaneColors.Night,
          progressPerSecond = snapshot.nowPlayingProgressPerSecond,
        )
      }
    }
    RemoteRow(
      modifier = RemoteModifier.fillMaxWidth(),
      horizontalArrangement = RemoteArrangement.spacedBy(6.rdp, RemoteAlignment.CenterHorizontally),
      verticalAlignment = RemoteAlignment.CenterVertically,
    ) {
      TransportButton(
        action = widgetAction(WidgetAction.Previous),
        icon = Icons.Filled.SkipPrevious,
        label = "Previous",
        enabled = snapshot.isSupported(RcspCommand.PreviousTrack),
        primary = false,
        compact = false,
      )
      TransportButton(
        action = widgetAction(if (playing) WidgetAction.Pause else WidgetAction.Play),
        icon = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
        label = if (playing) "Pause" else "Play",
        enabled = snapshot.isSupported(if (playing) RcspCommand.Pause else RcspCommand.Play),
        primary = true,
        compact = false,
        rippling = playing,
      )
      TransportButton(
        action = widgetAction(WidgetAction.Next),
        icon = Icons.Filled.SkipNext,
        label = "Next",
        enabled = snapshot.isSupported(RcspCommand.NextTrack),
        primary = false,
        compact = false,
      )
    }
  }
}

@Composable
@RemoteComposable
private fun TransportButton(
  action: RemoteAction,
  icon: ImageVector,
  label: String,
  enabled: Boolean,
  primary: Boolean,
  compact: Boolean,
  rippling: Boolean = false,
) {
  val colors = RemoteMaterialTheme.colorScheme
  val size =
    when {
      primary && compact -> 52.rdp
      primary -> 56.rdp
      // Wear's minimum touch target, at every size.
      else -> 48.rdp
    }
  if (primary) {
    // A little pool: still water while paused, waves and bubbles while playing. The water is a
    // canvas layered under a transparent button, not a drawWithContent modifier: Android 16's
    // platform player recurses forever on DrawContent inside a modifier.
    RemoteBox(
      modifier = RemoteModifier.size(size).clip(RemoteRoundedCornerShape(size / 2)),
      contentAlignment = RemoteAlignment.Center,
    ) {
      WaterBackground(
        RemoteModifier.fillMaxSize(),
        colors = if (enabled) WaterColors.Pool else WaterColors.Night,
        level = 0.42f,
        bubbles = if (rippling) 4 else 0,
        clock = if (rippling) LocalSwimClock.current else 1.1f.rf,
      )
      TransportIconButton(action, icon, label, enabled, primary, size)
    }
  } else {
    TransportIconButton(action, icon, label, enabled, primary, size)
  }
}

@Composable
@RemoteComposable
private fun TransportIconButton(
  action: RemoteAction,
  icon: ImageVector,
  label: String,
  enabled: Boolean,
  primary: Boolean,
  size: RemoteDp,
) {
  val colors = RemoteMaterialTheme.colorScheme
  RemoteIconButton(
    onClick = action,
    modifier = RemoteModifier.size(size),
    enabled = enabled.rb,
    colors =
      if (primary) {
        RemoteIconButtonDefaults.iconButtonColors(
          containerColor = Color.Transparent.rc,
          contentColor = WidgetColors.onWater.rc,
        )
      } else {
        RemoteIconButtonDefaults.iconButtonColors(
          containerColor = colors.surfaceContainerHigh,
          contentColor = colors.onSurface,
        )
      },
  ) {
    RemoteIcon(icon.toRemoteImageVector(), label.rs)
  }
}

/**
 * The headset MP3 playlist as play buttons: tapping an episode starts it on the headset. Episodes
 * are named from their source/sync record, never from the storage filename.
 */
@Composable
@RemoteComposable
private fun LocalAudioPlaylistWidgetContent(snapshot: HeadsetSnapshot, itemLimit: Int) {
  val colors = RemoteMaterialTheme.colorScheme
  val tracks = snapshot.localAudio.take(itemLimit)
  RemoteColumn(
    modifier = RemoteModifier.fillMaxSize(),
    verticalArrangement = RemoteArrangement.spacedBy(6.rdp, RemoteAlignment.CenterVertically),
    horizontalAlignment = RemoteAlignment.CenterHorizontally,
  ) {
    if (tracks.isEmpty()) {
      RemoteText(
        text = "No episodes on your headphones".rs,
        modifier = RemoteModifier.fillMaxWidth(),
        style = RemoteMaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant,
        textAlign = RemoteTextAlign.Center,
        maxLines = 2,
        overflow = RemoteTextOverflow.Ellipsis,
      )
    } else {
      tracks.forEach { track ->
        PlaylistButton(track, enabled = snapshot.isSupported(RcspCommand.PlayLocalAudio(track.id)))
      }
    }
  }
}

/**
 * Small playlist: the whole widget is the button for one episode. The widget background carries the
 * button colour (see [playlistBackground]) so there is no pill inside a pill.
 */
@Composable
@RemoteComposable
private fun CompactPlaylistWidgetContent(snapshot: HeadsetSnapshot) {
  val colors = RemoteMaterialTheme.colorScheme
  val track = snapshot.compactPlaylistTrack
  if (track == null) {
    LocalAudioPlaylistWidgetContent(snapshot, itemLimit = 1)
    return
  }
  val content = if (track.playing) WidgetColors.onWater.rc else colors.onSurface
  RemoteBox(RemoteModifier.fillMaxSize()) {
    if (track.playing) {
      WaterBackground(
        RemoteModifier.fillMaxSize(),
        level = 0.3f,
        clock = LocalSwimClock.current,
      )
    }
    RemoteRow(
      modifier =
        RemoteModifier.fillMaxSize()
          .clickable(
            playTrackAction(track.id),
            enabled = snapshot.isSupported(RcspCommand.PlayLocalAudio(track.id)).rb,
            role = RemoteRole.Button,
          )
          .semantics {
            contentDescription =
              "${if (track.playing) "Playing" else "Play"} ${track.podcast.episodeTitle}".rs
          },
      horizontalArrangement = RemoteArrangement.spacedBy(8.rdp, RemoteAlignment.CenterHorizontally),
      verticalAlignment = RemoteAlignment.CenterVertically,
    ) {
      RemoteIcon(
        (if (track.playing) Icons.Filled.GraphicEq else Icons.Filled.PlayArrow)
          .toRemoteImageVector(),
        null,
        modifier = RemoteModifier.size(24.rdp),
        tint = content,
      )
      RemoteText(
        text = track.podcast.episodeTitle.rs,
        style = RemoteMaterialTheme.typography.titleSmall,
        color = content,
        maxLines = 2,
        overflow = RemoteTextOverflow.Ellipsis,
      )
    }
  }
}

/** The one episode the small playlist shows: the playing one, else the first. */
private val HeadsetSnapshot.compactPlaylistTrack: LocalAudioTrack?
  get() = localAudio.firstOrNull { it.playing } ?: localAudio.firstOrNull()

/** Container colour for the playlist widget: the small size takes its single button's colour. */
private fun playlistBackground(snapshot: HeadsetSnapshot, compact: Boolean): Color {
  val track = snapshot.compactPlaylistTrack
  return when {
    !compact || track == null -> WidgetColors.background
    track.playing -> WaterColors.Pool.frontWave
    else -> WidgetColors.scheme.surfaceContainer
  }
}

@Composable
@RemoteComposable
private fun PlaylistButton(track: LocalAudioTrack, enabled: Boolean) {
  if (!track.playing) {
    PlaylistButtonContent(track, enabled)
    return
  }
  // The playing episode is the one in the water, a canvas layered under a transparent button.
  RemoteBox(RemoteModifier.fillMaxWidth().height(PlaylistButtonHeight).clip(RemoteCircleShape)) {
    WaterBackground(
      RemoteModifier.fillMaxSize(),
      level = 0.3f,
      crests = 3,
      clock = LocalSwimClock.current,
    )
    PlaylistButtonContent(track, enabled)
  }
}

private val PlaylistButtonHeight = 52.rdp

@Composable
@RemoteComposable
private fun PlaylistButtonContent(track: LocalAudioTrack, enabled: Boolean) {
  val colors = RemoteMaterialTheme.colorScheme
  val content = if (track.playing) WidgetColors.onWater.rc else colors.onSurface
  RemoteButton(
    onClick = playTrackAction(track.id),
    modifier =
      RemoteModifier.fillMaxWidth()
        .let { if (track.playing) it.height(PlaylistButtonHeight) else it }
        .semantics {
          contentDescription =
            "${if (track.playing) "Playing" else "Play"} ${track.podcast.episodeTitle}".rs
        },
    enabled = enabled.rb,
    colors =
      RemoteButtonDefaults.buttonColors(
        containerColor = if (track.playing) Color.Transparent.rc else colors.surfaceContainer,
        contentColor = content,
        iconColor = content,
      ),
  ) {
    RemoteIcon(
      (if (track.playing) Icons.Filled.GraphicEq else Icons.Filled.PlayArrow).toRemoteImageVector(),
      null,
      modifier = RemoteModifier.size(RemoteButtonDefaults.SmallIconSize),
    )
    RemoteText(
      text = track.podcast.episodeTitle.rs,
      modifier = RemoteModifier.padding(start = 8.rdp).weight(1f.rf),
      style = RemoteMaterialTheme.typography.labelSmall,
      maxLines = 2,
      overflow = RemoteTextOverflow.Ellipsis,
    )
  }
}

/**
 * Podcast sync from the phone: a ring filling with water as files land, and one status line. Large
 * swaps the ring for a swimming lane while files copy — each file is a lap — plus a detail line.
 */
@Composable
@RemoteComposable
private fun SyncStatusWidgetContent(snapshot: HeadsetSnapshot, compact: Boolean) {
  val sync = snapshot.sync
  val colors = RemoteMaterialTheme.colorScheme
  val detail =
    when (sync) {
      is CompanionSyncStatus.Running ->
        sync.syncLap?.let { "Lap ${it.lap} of ${sync.filesTotal}" } ?: sync.progressLabel
      CompanionSyncStatus.Unavailable -> "Open Cadence on phone"
      else -> null
    }
  RemoteColumn(
    modifier =
      RemoteModifier.fillMaxSize().semantics {
        contentDescription = "Podcast sync, ${sync.widgetLabel}".rs
      },
    verticalArrangement = RemoteArrangement.spacedBy(6.rdp, RemoteAlignment.CenterVertically),
    horizontalAlignment = RemoteAlignment.CenterHorizontally,
  ) {
    if (compact) {
      RemoteRow(verticalAlignment = RemoteAlignment.CenterVertically) {
        SyncRing(sync, compact = true)
        RemoteText(
          text = sync.widgetLabel.rs,
          modifier = RemoteModifier.padding(start = 10.rdp),
          style = RemoteMaterialTheme.typography.titleSmall,
          color = colors.onSurface,
          maxLines = 2,
          overflow = RemoteTextOverflow.Ellipsis,
        )
      }
    } else {
      val lap = sync.syncLap
      if (lap != null) {
        SwimLaneProgress(
          lap = lap,
          modifier =
            RemoteModifier.fillMaxWidth(0.82f)
              .height(24.rdp)
              .clip(RemoteRoundedCornerShape(12.rdp)),
          colors = LaneColors.Night,
        )
      } else {
        SyncRing(sync, compact = false)
      }
      // Centred text has to fill the width: the watch's renderer centres it within the space it was
      // offered, so in a box that only wraps the text it starts too far right and is cut off.
      RemoteColumn(
        modifier = RemoteModifier.fillMaxWidth(),
        horizontalAlignment = RemoteAlignment.CenterHorizontally,
      ) {
        RemoteText(
          text = sync.widgetLabel.rs,
          modifier = RemoteModifier.fillMaxWidth(),
          style = RemoteMaterialTheme.typography.titleSmall,
          color = colors.onSurface,
          textAlign = RemoteTextAlign.Center,
          maxLines = 1,
          overflow = RemoteTextOverflow.Ellipsis,
        )
        if (detail != null) {
          RemoteText(
            text = detail.rs,
            modifier = RemoteModifier.fillMaxWidth(),
            style = RemoteMaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            textAlign = RemoteTextAlign.Center,
            maxLines = 1,
            overflow = RemoteTextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
@RemoteComposable
private fun SyncRing(sync: CompanionSyncStatus, compact: Boolean) {
  val colors = RemoteMaterialTheme.colorScheme
  val accent = sync.accent()
  val water = sync.ringWater
  val ringSize = if (compact) 48.rdp else 60.rdp
  RemoteBox(
    modifier =
      RemoteModifier.size(ringSize).let {
        if (water == null) it else it.clip(RemoteRoundedCornerShape(ringSize / 2))
      },
    contentAlignment = RemoteAlignment.Center,
  ) {
    // The ring fills with water as files land; a full pool once everything is synced.
    if (water != null) {
      WaterBackground(
        RemoteModifier.fillMaxSize(),
        colors = water,
        level = 0.9f - sync.progressFraction * 0.65f,
        bubbles = if (sync is CompanionSyncStatus.Running) 3 else 0,
        clock = if (sync is CompanionSyncStatus.Running) LocalSwimClock.current else 0.6f.rf,
      )
    }
    RemoteCircularProgressIndicator(
      progress = sync.progressFraction.rf,
      modifier = RemoteModifier.fillMaxSize(),
      colors =
        RemoteProgressIndicatorDefaults.colors(
          indicatorColor = accent,
          trackColor = colors.surfaceContainerHigh,
        ),
      strokeWidth = if (compact) 4.rdp else 6.rdp,
    )
    RemoteIcon(
      sync.widgetIcon.toRemoteImageVector(),
      null,
      modifier = RemoteModifier.size(if (compact) 22.rdp else 28.rdp),
      tint = accent,
    )
  }
}

@Composable
@RemoteComposable
private fun CompanionSyncStatus.accent(): RemoteColor {
  val colors = RemoteMaterialTheme.colorScheme
  return when (this) {
    is CompanionSyncStatus.Failed -> colors.error
    CompanionSyncStatus.Unavailable -> colors.onSurfaceVariant
    is CompanionSyncStatus.Running -> colors.primary
    CompanionSyncStatus.Idle,
    is CompanionSyncStatus.Complete -> colors.tertiary
  }
}

/** Broadcast actions make widgets independently operable without creating a headset transport. */
class WearWidgetActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.getStringExtra(ExtraAction)?.let(WidgetAction::fromWire) ?: return
    val trackId = intent.getLongExtra(ExtraTrackId, -1L)
    if (action == WidgetAction.PlayTrack && trackId !in 0L..UInt.MAX_VALUE.toLong()) return
    val pendingResult = goAsync()
    widgetScope.launch {
      try {
        val gateway = WearCompanionServices.gateway(context)
        gateway.execute(
          when (action) {
            WidgetAction.Previous -> HeadsetAction.PreviousTrack
            WidgetAction.Play -> HeadsetAction.Play
            WidgetAction.Pause -> HeadsetAction.Pause
            WidgetAction.Next -> HeadsetAction.NextTrack
            WidgetAction.PlayTrack -> HeadsetAction.PlayLocalAudio(trackId.toUInt())
          },
        )
      } finally {
        WearWidgets.updateAll(context.applicationContext)
        pendingResult.finish()
      }
    }
  }
}

/** Refreshes every active instance after Data Layer state or a widget command changes. */
object WearWidgets {
  fun updateAll(context: Context) {
    widgetScope.launch {
      ModeAndControlsWearWidget().triggerUpdateAll(context)
      LocalAudioPlaylistWearWidget().triggerUpdateAll(context)
      SyncStatusWearWidget().triggerUpdateAll(context)
    }
  }
}

@Composable
@RemoteComposable
private fun widgetAction(action: WidgetAction) = rememberPendingIntentAction { context ->
  PendingIntent.getBroadcast(
    context,
    action.ordinal,
    Intent(context, WearWidgetActionReceiver::class.java).putExtra(ExtraAction, action.wireName),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
  )
}

@Composable
@RemoteComposable
private fun playTrackAction(trackId: UInt) = rememberPendingIntentAction { context ->
  PendingIntent.getBroadcast(
    context,
    // One PendingIntent per track: request codes must differ or extras collapse onto one intent.
    PlayTrackRequestCodeBase + (trackId.toLong() % PlayTrackRequestCodeSpan).toInt(),
    Intent(context, WearWidgetActionReceiver::class.java)
      .putExtra(ExtraAction, WidgetAction.PlayTrack.wireName)
      .putExtra(ExtraTrackId, trackId.toLong()),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
  )
}

private enum class WidgetAction(val wireName: String) {
  Previous("previous"),
  Play("play"),
  Pause("pause"),
  Next("next"),
  PlayTrack("play_track");

  companion object {
    fun fromWire(value: String): WidgetAction? = entries.firstOrNull { it.wireName == value }
  }
}

private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
private const val ExtraAction = "ee.schimke.cadence.wear.widgets.ACTION"
private const val ExtraTrackId = "ee.schimke.cadence.wear.widgets.TRACK_ID"
private const val PlayTrackRequestCodeBase = 1_000
private const val PlayTrackRequestCodeSpan = 100_000L

/** Matches the Wear Material 3 dark surface the widget content is themed against. */
private object WidgetColors {
  val background = Color(0xFF0E0E11)
  /** Icons and text sitting on [WaterColors.Pool]. */
  val onWater = Color(0xFF06243D)
  /** Same defaults RemoteMaterialTheme uses, for colours needed outside composition. */
  val scheme = ColorScheme()
}

private val CompanionSyncStatus.widgetLabel: String
  get() =
    when (this) {
      CompanionSyncStatus.Unavailable -> "Waiting for phone"
      CompanionSyncStatus.Idle -> "Up to date"
      is CompanionSyncStatus.Running -> sourceName?.let { "Syncing $it" } ?: "Syncing"
      is CompanionSyncStatus.Complete -> detail
      is CompanionSyncStatus.Failed -> "Sync failed"
    }

private val CompanionSyncStatus.widgetIcon: ImageVector
  get() =
    when (this) {
      CompanionSyncStatus.Unavailable -> Icons.Filled.PhonelinkErase
      CompanionSyncStatus.Idle,
      is CompanionSyncStatus.Complete -> Icons.Filled.Check
      is CompanionSyncStatus.Running -> Icons.Filled.Sync
      is CompanionSyncStatus.Failed -> Icons.Filled.PriorityHigh
    }

/** Each file being copied is a lap; null until there is a file count to swim. */
private val CompanionSyncStatus.syncLap: SwimLap?
  get() =
    (this as? CompanionSyncStatus.Running)
      ?.takeIf { it.filesTotal > 0 }
      ?.let { SwimLap.ofOverall(it.filesCompleted.toFloat() / it.filesTotal, it.filesTotal) }

private val CompanionSyncStatus.ringWater: WaterColors?
  get() =
    when (this) {
      is CompanionSyncStatus.Running -> WaterColors.Night
      CompanionSyncStatus.Idle,
      is CompanionSyncStatus.Complete -> WaterColors.Lagoon
      is CompanionSyncStatus.Failed,
      CompanionSyncStatus.Unavailable -> null
    }

/** The playing track as a lap: track N of the playlist is lap N. */
private val HeadsetSnapshot.nowPlayingLap: SwimLap?
  get() {
    val media = media ?: return null
    val track = media.index ?: localAudio.firstOrNull { it.playing }?.index ?: return null
    return SwimLap.ofTrack(track, media.positionMs, media.durationMs)
  }

/** Lets the swimmer keep pace with playback between widget updates. */
private val HeadsetSnapshot.nowPlayingProgressPerSecond: Float
  get() {
    val duration = media?.durationMs ?: return 0f
    return if (media?.playing == true && duration > 0) 1000f / duration else 0f
  }

private val SwimLap.description: String
  get() =
    "Lap $lap, ${(progress * 100).toInt()}% swum, ${if (isOdd) "swimming out" else "swimming back"}"

/** Ring fill: transfer progress while running, full once done, empty otherwise. */
private val CompanionSyncStatus.progressFraction: Float
  get() =
    when (this) {
      is CompanionSyncStatus.Running ->
        if (filesTotal > 0) (filesCompleted.toFloat() / filesTotal).coerceIn(0f, 1f) else 0f
      CompanionSyncStatus.Idle,
      is CompanionSyncStatus.Complete -> 1f
      is CompanionSyncStatus.Failed -> 1f
      CompanionSyncStatus.Unavailable -> 0f
    }

/** Previews use Glance Wear's own container shapes: rectangular, round (Samsung) and squircle. */
@Composable
private fun WidgetPreview(
  params: WearWidgetParams,
  background: Color = WidgetColors.background,
  content: @Composable @RemoteComposable () -> Unit,
) {
  WearWidgetPreview(params, background = WearWidgetBrush.color(background.rc)) {
    // Pinned so a still preview renders the same water every time; the animated preview pins
    // its own moment inside this one.
    SwimClockAt(0f) { RemoteMaterialTheme { content() } }
  }
}

/** The now playing widget as the watch gets it, edge to edge when large, at a pinned moment. */
@Composable
private fun NowPlayingPreview(params: WearWidgetParams, seconds: Float = 0f) {
  val document =
    remember(params, seconds) {
      nowPlayingDocument(params) {
        SwimClockAt(seconds) { ModeAndControlsWidgetContent(previewSnapshot, params) }
      }
    }
  WearWidgetPreview(document, params)
}

private val WearWidgetParams.isCompact: Boolean
  get() = containerType == ContainerInfo.CONTAINER_TYPE_SMALL

@Preview(name = "Now playing · rectangular", showBackground = true, backgroundColor = 0xFF8A8A8E)
@Composable
fun ModeAndControlsWearWidgetRectangularPreview(
  @PreviewParameter(RectangularAllWidgetPreviewParams::class) params: WearWidgetParams,
) {
  NowPlayingPreview(params)
}

@Preview(
  name = "Now playing · round (Samsung)",
  showBackground = true,
  backgroundColor = 0xFF8A8A8E,
)
@Composable
fun ModeAndControlsWearWidgetRoundPreview(
  @PreviewParameter(RoundAllWidgetPreviewParams::class) params: WearWidgetParams,
) {
  NowPlayingPreview(params)
}

@Preview(name = "Now playing · squircle", showBackground = true, backgroundColor = 0xFF8A8A8E)
@Composable
fun ModeAndControlsWearWidgetSquirclePreview(
  @PreviewParameter(SquircleAllWidgetPreviewParams::class) params: WearWidgetParams,
) {
  NowPlayingPreview(params)
}

/**
 * The slots a stock Wear OS 7 watch gives a tile and a large widget, on 227 dp and 216 dp screens.
 */
class StockWatchPreviewParams : PreviewParameterProvider<WearWidgetParams> {
  override val values =
    sequenceOf(165.6f to 114.2f, 187.4f to 112f, 156.8f to 109f, 177.5f to 96f).map {
      (width, height) ->
      WearWidgetParams(
        instanceId = WidgetInstanceId(WidgetInstanceId.WIDGET_CAROUSEL_NAMESPACE, 0),
        containerType = ContainerInfo.CONTAINER_TYPE_LARGE,
        widthDp = width,
        heightDp = height,
        horizontalPaddingDp = 8f,
        verticalPaddingDp = 8f,
        cornerRadiusDp = 26f,
      )
    }
}

@Preview(name = "Now playing · stock watch", showBackground = true, backgroundColor = 0xFF8A8A8E)
@Composable
fun ModeAndControlsWearWidgetStockWatchPreview(
  @PreviewParameter(StockWatchPreviewParams::class) params: WearWidgetParams,
) {
  NowPlayingPreview(params)
}

/** Playing: the play/pause button is a pool of moving water. */
@Preview(
  name = "Now playing · animated",
  widthDp = 240,
  heightDp = 240,
  showBackground = true,
  backgroundColor = 0xFF8A8A8E,
)
@AnimatedPreview(durationMs = 3000, frameIntervalMs = 80, showCurves = false)
@Composable
fun ModeAndControlsWearWidgetAnimatedPreview(
  @PreviewParameter(RoundAllWidgetPreviewParams::class) params: WearWidgetParams,
) {
  val seconds = rememberPreviewSeconds()
  key(seconds) { NowPlayingPreview(params, seconds) }
}

@Preview(name = "Playlist · rectangular", showBackground = true, backgroundColor = 0xFF8A8A8E)
@Composable
fun LocalAudioPlaylistWearWidgetRectangularPreview(
  @PreviewParameter(RectangularAllWidgetPreviewParams::class) params: WearWidgetParams,
) {
  WidgetPreview(params, playlistBackground(previewSnapshot, params.isCompact)) {
    PlaylistWidget(previewSnapshot, params.isCompact)
  }
}

@Preview(name = "Playlist · round (Samsung)", showBackground = true, backgroundColor = 0xFF8A8A8E)
@Composable
fun LocalAudioPlaylistWearWidgetRoundPreview(
  @PreviewParameter(RoundAllWidgetPreviewParams::class) params: WearWidgetParams,
) {
  WidgetPreview(params, playlistBackground(previewSnapshot, params.isCompact)) {
    PlaylistWidget(previewSnapshot, params.isCompact)
  }
}

@Preview(name = "Playlist · squircle", showBackground = true, backgroundColor = 0xFF8A8A8E)
@Composable
fun LocalAudioPlaylistWearWidgetSquirclePreview(
  @PreviewParameter(SquircleAllWidgetPreviewParams::class) params: WearWidgetParams,
) {
  WidgetPreview(params, playlistBackground(previewSnapshot, params.isCompact)) {
    PlaylistWidget(previewSnapshot, params.isCompact)
  }
}

@Preview(name = "Sync · rectangular", showBackground = true, backgroundColor = 0xFF8A8A8E)
@Composable
fun SyncStatusWearWidgetRectangularPreview(
  @PreviewParameter(RectangularAllWidgetPreviewParams::class) params: WearWidgetParams,
) {
  WidgetPreview(params) { SyncStatusWidgetContent(previewSnapshot, params.isCompact) }
}

@Preview(name = "Sync · round (Samsung)", showBackground = true, backgroundColor = 0xFF8A8A8E)
@Composable
fun SyncStatusWearWidgetRoundPreview(
  @PreviewParameter(RoundAllWidgetPreviewParams::class) params: WearWidgetParams,
) {
  WidgetPreview(params) { SyncStatusWidgetContent(previewSnapshot, params.isCompact) }
}

@Preview(name = "Sync · squircle", showBackground = true, backgroundColor = 0xFF8A8A8E)
@Composable
fun SyncStatusWearWidgetSquirclePreview(
  @PreviewParameter(SquircleAllWidgetPreviewParams::class) params: WearWidgetParams,
) {
  WidgetPreview(params) { SyncStatusWidgetContent(previewSnapshot, params.isCompact) }
}

private val previewSnapshot =
  HeadsetSnapshot(
    connection = ee.schimke.cadence.wear.HeadsetConnection.Authenticated("OpenSwim Pro"),
    mode = WorkingMode.LocalAudio,
    media =
      HeadsetMedia(
        playing = true,
        index = 2,
        total = 2,
        positionMs = 640_000,
        durationMs = 1_800_000,
      ),
    capabilities =
      RcspCapabilities()
        .withSupported(
          RcspCommand.Play.id,
          RcspCommand.Pause.id,
          RcspCommand.NextTrack.id,
          RcspCommand.PreviousTrack.id,
          RcspCommand.PlayLocalAudio(1u).id,
        ),
    localAudio =
      listOf(
        LocalAudioTrack(
          podcast =
            SyncedPodcastTrack(
              episodeKey = "morning-swim",
              sourceRevision = "rev-1",
              audioVersion = "mp3-1",
              episodeTitle = "Morning Swim",
              podcastTitle = "Saltwater Daily",
              sectionId = "whole-episode",
              sectionStartMs = 0,
              sectionEndMs = 1_800_000,
              storage = HeadsetAudioStorage(trackId = 1u, fileName = "storage-only.mp3"),
            ),
          index = 1,
          playing = true,
        ),
        LocalAudioTrack(
          podcast =
            SyncedPodcastTrack(
              episodeKey = "tide-pool",
              sourceRevision = "rev-2",
              audioVersion = "mp3-2",
              episodeTitle = "Tide Pool Notes: Reading the Shoreline at Dawn",
              podcastTitle = "Saltwater Daily",
              sectionId = "whole-episode",
              sectionStartMs = 0,
              sectionEndMs = 1_800_000,
              storage = HeadsetAudioStorage(trackId = 2u, fileName = "storage-only-2.mp3"),
            ),
          index = 2,
          playing = false,
        ),
      ),
    sync = CompanionSyncStatus.Running("Morning Swim", filesCompleted = 2, filesTotal = 4),
  )
