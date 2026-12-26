package ee.schimke.cadence.devices

import androidx.compose.runtime.*
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitDialogParent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.openDirectoryPicker
import java.awt.KeyboardFocusManager
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import kotlin.coroutines.resume
import kotlinx.coroutines.*
import okio.Path
import okio.Path.Companion.toOkioPath

@Composable
actual fun rememberFileExplorerOpenLauncher(
  onGranted: (name: String, path: Path) -> Unit,
): () -> Unit {
  val scope = rememberCoroutineScope()
  val callback by rememberUpdatedState(onGranted)
  return { scope.launch { chooseDirectory()?.let { callback(it.name, it.toOkioPath()) } } }
}

/** Asks for a folder in the system's own picker: Finder's, Explorer's or the desktop portal's. */
suspend fun chooseDirectory(): java.io.File? {
  val window = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow
  return try {
    FileKit.openDirectoryPicker(
        dialogSettings =
          FileKitDialogSettings(
            title = "Choose a folder",
            parent = window?.let { FileKitDialogParent.awt(it) },
          ),
      )
      ?.file
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    // A Linux desktop without the file chooser portal still gets a picker, if a plainer one.
    System.err.println("Cadence: no system folder picker (${e.message}); using Java's")
    chooseDirectoryInJava(window)
  }
}

private suspend fun chooseDirectoryInJava(window: java.awt.Window?): java.io.File? =
  suspendCancellableCoroutine { continuation ->
    SwingUtilities.invokeLater {
      if (continuation.isActive) {
        val picker = JFileChooser().apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY }
        val approved = picker.showOpenDialog(window) == JFileChooser.APPROVE_OPTION
        if (continuation.isActive) continuation.resume(picker.selectedFile.takeIf { approved })
      }
    }
  }

/** Opens the folder in the system file manager (Finder, Explorer, the desktop's own). */
@Composable
actual fun rememberOpenInFilesApp(): ((Path) -> Boolean)? =
  if (java.awt.Desktop.isDesktopSupported())
    { path -> runCatching { java.awt.Desktop.getDesktop().open(path.toFile()) }.isSuccess }
  else null

private val usbEjector = UsbEjector()

/**
 * Ejects the drive itself. Offered only while one of [paths] is on a mounted USB drive, so it goes
 * away once the drive is ejected, even though the headphones may stay plugged in to charge.
 */
@Composable
actual fun rememberEjectUsb(
  paths: List<String>,
  onMessage: (String) -> Unit,
): (() -> Boolean)? {
  val scope = rememberCoroutineScope()
  val message by rememberUpdatedState(onMessage)
  var volume by remember { mutableStateOf<UsbVolume?>(null) }
  var ejecting by remember { mutableStateOf(false) }
  LaunchedEffect(paths) {
    while (true) {
      volume = withContext(Dispatchers.IO) { runCatching { usbEjector.find(paths) }.getOrNull() }
      delay(2_000)
    }
  }
  val current = volume ?: return null
  return {
    if (!ejecting) {
      ejecting = true
      scope.launch {
        try {
          message("Ejecting ${current.name}… Don't unplug it yet.")
          val result = withContext(Dispatchers.IO) { usbEjector.eject(current) }
          volume = withContext(Dispatchers.IO) { usbEjector.find(paths) }
          message(result)
        } finally {
          ejecting = false
        }
      }
    }
    true
  }
}
