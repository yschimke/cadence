package ee.schimke.cadence.devices

import java.io.File
import java.io.IOException
import java.nio.file.FileStore
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/** A mounted USB drive: [root] is where it is mounted, [device] what the OS calls it. */
data class UsbVolume(val root: Path, val device: String) {
  /** The drive's label where it is part of the mount path, else the path itself (`E:\`). */
  val name: String
    get() = root.fileName?.toString() ?: root.toString()
}

data class CommandResult(val exitCode: Int, val output: String)

/**
 * Safely unmounts the USB drive a folder is on, with the operating system's own tool, so files
 * still being written back reach the drive before it is unplugged. Only drives the system reports
 * as external or removable are offered: a folder on the computer's own disk never is.
 */
class UsbEjector(
  private val os: Os = Os.current(),
  private val mountOf: (Path) -> UsbVolume? = ::mountedVolume,
  private val linuxUsbDevice: (device: String) -> Boolean = ::isLinuxUsbDevice,
  private val windowsRemovable: (Path) -> Boolean = ::isWindowsRemovable,
  private val run: (List<String>) -> CommandResult = ::runCommand,
) {
  enum class Os {
    Linux,
    Mac,
    Windows;

    companion object {
      fun current(name: String = System.getProperty("os.name").orEmpty()): Os =
        when {
          name.startsWith("Mac") -> Mac
          name.startsWith("Windows") -> Windows
          else -> Linux
        }
    }
  }

  /** The last volume `diskutil` was asked about, since callers look for one every few seconds. */
  @Volatile private var checkedOnMac: Pair<UsbVolume, Boolean>? = null

  /** The first of [paths] that is on a mounted USB drive, as that drive. Blocks on file access. */
  fun find(paths: List<String>): UsbVolume? = paths.firstNotNullOfOrNull { path ->
    path
      .takeIf { it.isNotBlank() }
      ?.let { runCatching { mountOf(File(it).toPath().toRealPath()) }.getOrNull() }
      ?.takeIf(::isEjectable)
  }

  private fun isEjectable(volume: UsbVolume): Boolean =
    when (os) {
      Os.Linux -> linuxUsbDevice(volume.device)
      // Explorer ejects drive letters, not a drive mounted in a folder such as `C:\mnt`.
      Os.Windows -> DRIVE_ROOT.matches(volume.root.toString()) && windowsRemovable(volume.root)
      Os.Mac ->
        volume.root.startsWith("/Volumes") &&
          (checkedOnMac?.takeIf { it.first == volume }?.second
            ?: isExternalOnMac(volume)?.also { checkedOnMac = volume to it }
            ?: false)
    }

  /** Null when `diskutil` couldn't say, so it is asked again. */
  private fun isExternalOnMac(volume: UsbVolume): Boolean? {
    val info = run(listOf("diskutil", "info", volume.root.toString()))
    if (info.exitCode != 0) return null
    return Regex("""(?m)^\s*(Protocol:\s+USB|Device Location:\s+External)\s*$""")
      .containsMatchIn(info.output)
  }

  /** Ejects [volume] and says what happened, in words. Blocks until its files are written back. */
  fun eject(volume: UsbVolume): String {
    val result =
      try {
        run(command(volume))
      } catch (_: IOException) {
        return "Cadence can't eject drives on this computer. Eject ${volume.name} from your file manager."
      }
    return when {
      result.exitCode == 0 -> "Ejected ${volume.name}. You can unplug it now."
      result.output.contains("busy", ignoreCase = true) ||
        result.output.contains("in use", ignoreCase = true) ||
        result.output.contains("dissent", ignoreCase = true) ->
        "${volume.name} is in use. Close anything using its files, then eject again."
      else -> "Couldn't eject ${volume.name}. Don't unplug it yet: eject it from your file manager."
    }
  }

  private fun command(volume: UsbVolume): List<String> =
    when (os) {
      // Unmounts without powering the port off, so the headphones keep charging.
      Os.Linux ->
        listOf("udisksctl", "unmount", "--no-user-interaction", "--block-device", volume.device)
      Os.Mac -> listOf("diskutil", "eject", volume.root.toString())
      Os.Windows -> {
        val drive = volume.root.toString().take(2)
        require(DRIVE_ROOT.matches(volume.root.toString())) { "Not a drive: ${volume.root}" }
        // Explorer's own Eject. It returns at once, so wait for the drive to go before saying so.
        val script =
          "(New-Object -ComObject Shell.Application).Namespace(17).ParseName('$drive')" +
            ".InvokeVerb('Eject'); " +
            "foreach (\$i in 1..60) { Start-Sleep -Milliseconds 500; " +
            "if (-not ([System.IO.DriveInfo]'$drive').IsReady) { exit 0 } }; exit 1"
        listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", script)
      }
    }
}

private val DRIVE_ROOT = Regex("""[A-Za-z]:\\?""")

/** The mount [path] is on: the highest parent folder that is still on the same file store. */
private fun mountedVolume(path: Path): UsbVolume {
  val store: FileStore = Files.getFileStore(path)
  val root =
    generateSequence(path) { it.parent }
      .takeWhile { runCatching { Files.getFileStore(it) == store }.getOrDefault(false) }
      .last()
  return UsbVolume(root, store.name())
}

/** Whether a block device such as `/dev/sdb1` hangs off a USB port, from its sysfs location. */
internal fun isLinuxUsbDevice(
  device: String,
  sysBlock: Path = Path.of("/sys/class/block"),
): Boolean {
  if (!device.startsWith("/dev/")) return false
  return runCatching {
      val name = Path.of(device).toRealPath().fileName
      sysBlock.resolve(name).toRealPath().any { Regex("""usb\d+""").matches(it.toString()) }
    }
    .getOrDefault(false)
}

private fun isWindowsRemovable(root: Path): Boolean =
  Files.getFileStore(root).getAttribute("volume:isRemovable") == true

internal fun runCommand(command: List<String>): CommandResult {
  // To a file rather than a pipe, so the time limit also holds for a tool that never answers.
  val output = File.createTempFile("cadence-eject", ".txt")
  try {
    val process =
      ProcessBuilder(command)
        .redirectErrorStream(true)
        .redirectOutput(output)
        .apply {
          // The messages are matched in English.
          environment()["LC_ALL"] = "C"
        }
        .start()
    process.outputStream.close()
    // Writing back a large copy to slow storage takes minutes.
    if (!process.waitFor(10, TimeUnit.MINUTES)) {
      process.destroyForcibly()
      return CommandResult(-1, "Timed out")
    }
    return CommandResult(process.exitValue(), output.readText())
  } finally {
    output.delete()
  }
}
