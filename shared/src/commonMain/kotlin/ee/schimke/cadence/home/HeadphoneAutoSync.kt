package ee.schimke.cadence.home

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import ee.schimke.cadence.podcasts.LocalPodcastState
import ee.schimke.cadence.podcasts.PodcastController
import ee.schimke.cadence.podcasts.upToDateOnDevice
import ee.schimke.cadence.sync.SyncRepo
import ee.schimke.cadence.usb.UsbDevice
import ee.schimke.cadence.usb.UsbManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The attached USB device that matches the headphones, for the whole app rather than one screen.
 */
@ContributesIntoMap(AppScope::class)
@ViewModelKey(HeadphoneConnectionViewModel::class)
@Inject
class HeadphoneConnectionViewModel(syncRepo: SyncRepo, usbManager: UsbManager) : ViewModel() {
  val attachedDevice: StateFlow<UsbDevice?> =
    combine(usbManager.listDevices(), syncRepo.preferences) { devices, prefs ->
        devices.firstMatchOrNull(prefs?.usb_match.orEmpty())
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

  /** Kept here so recreating the UI doesn't repeat a failed copy. */
  val autoSync = HeadphoneAutoSync()
}

/**
 * Identifies the current headphone connection, or null while they are unplugged. Once storage is
 * chosen, a platform that can see whether it is mounted decides; otherwise the USB device does.
 */
@Composable
fun rememberHeadphoneConnection(podcasts: PodcastController): String? {
  val attached by
    metroViewModel<HeadphoneConnectionViewModel>().attachedDevice.collectAsStateWithLifecycle()
  val state by podcasts.state.collectAsStateWithLifecycle()
  val target = state.target
  val storage =
    remember(podcasts, target) {
      target.takeIf { it.isNotBlank() }?.let { podcasts.platform.storageConnected(it) }
    } ?: return attached?.let { "usb:${it.id}" }
  // Keyed, so newly chosen storage never starts out with the previous one's answer.
  val mounted = key(storage) { storage.collectAsStateWithLifecycle(initialValue = false).value }
  return if (mounted) "storage:$target" else null
}

/**
 * Decides when connected headphones copy without a tap: once when they are plugged in, and again
 * each time a download or processing adds something new while they stay plugged in. A copy that
 * failed waits for one of those, or for other storage to be chosen, rather than repeating; removing
 * an episode waits for a tap, since every copy rewrites all the files.
 */
class HeadphoneAutoSync {
  private data class Attempt(val connection: String, val target: String, val sections: Set<String>)

  private var last: Attempt? = null

  /** Whether to copy [podcasts] now, given the current [connection] (null while unplugged). */
  fun shouldCopy(connection: String?, podcasts: LocalPodcastState): Boolean {
    if (connection == null) {
      last = null
      return false
    }
    val step = headphoneSyncStep(podcasts, hasFolders = false, pluggedIn = true)
    if (!shouldCopyOnConnect(step)) return false
    // Compares what is prepared rather than watching for the step to change: a quick download can
    // start and finish between two looks at the state.
    val last = last ?: return true
    return last.connection != connection ||
      last.target != podcasts.target ||
      !last.sections.containsAll(podcasts.sectionIds())
  }

  /** Records an attempt to copy [podcasts], whether or not it worked. */
  fun attempted(connection: String, podcasts: LocalPodcastState) {
    last = Attempt(connection, podcasts.target, podcasts.sectionIds())
  }

  private fun LocalPodcastState.sectionIds() =
    library.manifests.flatMap { it.sections }.map { it.id }.toSet()
}

/**
 * The daily routine: connected headphones get newly prepared episodes without another tap. Lives
 * above the screens, so Download syncs from whichever one it was pressed on.
 */
@Composable
fun SyncConnectedHeadphones(
  podcasts: PodcastController,
  connection: String?,
  autoSync: HeadphoneAutoSync = metroViewModel<HeadphoneConnectionViewModel>().autoSync,
  onResult: suspend (ok: Boolean) -> Unit,
) {
  val state by podcasts.state.collectAsStateWithLifecycle()
  // Outlives the effect: the copy itself changes the state, which would otherwise cancel it.
  val scope = rememberCoroutineScope()
  var attempting by remember { mutableStateOf(false) }
  LaunchedEffect(connection, state, attempting) {
    if (attempting || !autoSync.shouldCopy(connection, state)) return@LaunchedEffect
    if (connection == null) return@LaunchedEffect
    attempting = true
    scope.launch {
      var ok = false
      var copied = false
      try {
        var tried = podcasts.state.value
        // The volume mounts a moment after the USB device appears, so retry briefly.
        for (wait in listOf(1_000L, 2_000L, 4_000L, 8_000L)) {
          delay(wait)
          ok = podcasts.run {
            tried = this.state.value
            // A tap on Sync may have got there first, while this waited.
            if (!tried.upToDateOnDevice()) {
              copyToDevice()
              copied = true
            }
          }
          if (ok) break
        }
        // Only once an attempt finishes, so an interrupted copy is tried again.
        autoSync.attempted(connection, tried)
      } finally {
        attempting = false
      }
      // After clearing the guard: a result with an action waits for the user, and a reconnect
      // meanwhile must still copy.
      if (copied || !ok) onResult(ok)
    }
  }
}

/**
 * Says how a copy went. One that failed because the saved storage is gone offers to choose it
 * again.
 */
suspend fun SnackbarHostState.showSyncResult(
  podcasts: PodcastController,
  ok: Boolean,
  onChooseStorage: () -> Unit,
) {
  val message = podcasts.status.value
  if (!ok && needsStorageChoice(message)) {
    if (
      showSnackbar(message, actionLabel = "Choose storage", withDismissAction = true) ==
        SnackbarResult.ActionPerformed
    )
      onChooseStorage()
  } else showSnackbar(message)
}
