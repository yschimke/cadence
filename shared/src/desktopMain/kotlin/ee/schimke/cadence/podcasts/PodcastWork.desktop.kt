package ee.schimke.cadence.podcasts

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

@Composable
actual fun rememberPodcastWork(controller: PodcastController): PodcastWorkUi {
  val scope = rememberCoroutineScope()
  val fraction by controller.progress.collectAsStateWithLifecycle()
  val status by controller.status.collectAsStateWithLifecycle()
  // Runs in the foreground here, so "active" is simply one of these tasks being in flight.
  var running by remember { mutableStateOf(false) }
  var failure by remember { mutableStateOf<Pair<String, String>?>(null) }
  fun start(task: String, block: suspend PodcastController.() -> Unit) {
    if (running) return
    running = true
    failure = null
    scope.launch {
      try {
        if (!controller.run(block)) failure = task to controller.status.value
      } finally {
        running = false
      }
    }
  }
  return PodcastWorkUi(
    supportsDownload = controller.platform.supportsOriginalDownloads,
    active = running,
    status = status.takeIf { running },
    fraction = fraction.takeIf { running },
    error = failure?.second,
    failedTask = failure?.first,
    dismissError = { failure = null },
    download = { start("download") { downloadAndPrepare() } },
    process = { start("process") { prepare() } },
    refresh = { start("refresh") { refreshSource() } },
  )
}
