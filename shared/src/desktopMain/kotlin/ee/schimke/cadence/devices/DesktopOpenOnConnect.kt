package ee.schimke.cadence.devices

import ee.schimke.cadence.devices.UsbEjector.Os
import ee.schimke.cadence.platform.OpenOnConnect
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Registers with what already watches drives on the user's behalf, so no part of Cadence runs in
 * the background: a launchd agent on macOS, a systemd user service on Linux. The registered file is
 * the setting: it is on while that file exists.
 */
class DesktopOpenOnConnect
internal constructor(
  private val os: Os,
  private val home: File,
  /** Cadence's own launcher, which only Linux needs: macOS finds the app by its bundle id. */
  private val launcher: String,
  private val findDrive: (target: String) -> UsbVolume?,
  private val run: (List<String>) -> CommandResult,
) : OpenOnConnect {
  private val mutex = Mutex()

  private val file =
    if (os == Os.Mac) File(home, "Library/LaunchAgents/$AGENT.plist")
    else File(home, ".config/systemd/user/$SERVICE")

  /**
   * There while the drive is known to be connected, so other drives coming and going don't count.
   */
  private val connectedMarker = File(home, ".cadence/headphones-connected")

  override suspend fun isOn(): Boolean = withContext(Dispatchers.IO) { file.exists() }

  override suspend fun set(on: Boolean, target: String): String? = locked {
    try {
      if (on) {
        val drive =
          findDrive(target)
            ?: return@locked "Connect your headphones by USB and choose their drive in Cadence first."
        turnOn(drive)
      } else turnOff()
      null
    } catch (e: IOException) {
      System.err.println("Cadence: couldn't change opening on connect: ${e.message}")
      if (on) runCatching { turnOff() }
      "This computer didn't let Cadence change that."
    }
  }

  override suspend fun refresh(target: String) {
    locked {
      try {
        // Without the drive there, its mount can't be told from a folder on it.
        if (file.exists()) findDrive(target)?.let(::turnOn)
      } catch (e: IOException) {
        System.err.println("Cadence: couldn't update opening on connect: ${e.message}")
      }
    }
  }

  private suspend fun <T> locked(block: () -> T): T = mutex.withLock {
    withContext(Dispatchers.IO) { block() }
  }

  private fun turnOn(drive: UsbVolume) {
    val root = drive.root.toString()
    val content =
      if (os == Os.Mac) launchAgent(root, connectedMarker.path)
      else systemdService(launcher, checked("systemd-escape", "--path", "--suffix=mount", root))
    if (file.exists() && file.readText() == content) return
    file.parentFile.mkdirs()
    if (os == Os.Mac) {
      // Cadence is open already: the agent runs as soon as it is loaded.
      connectedMarker.parentFile.mkdirs()
      connectedMarker.writeText("")
      if (file.exists()) run(listOf("launchctl", "bootout", "${session()}/$AGENT"))
      file.writeText(content)
      // Unloading the old one finishes in the background, and loading fails until it has.
      val load = listOf("launchctl", "bootstrap", session(), file.path)
      if (
        (1..5).none { attempt ->
          if (attempt > 1) Thread.sleep(500)
          run(load).exitCode == 0
        }
      )
        throw IOException("launchctl bootstrap failed")
    } else {
      file.writeText(content)
      checked("systemctl", "--user", "daemon-reload")
      // Not enable, which would leave the previous drive's link behind.
      checked("systemctl", "--user", "reenable", SERVICE)
    }
  }

  private fun turnOff() {
    if (!file.exists()) return
    // Best effort: without its file neither comes back at the next login.
    if (os == Os.Mac) run(listOf("launchctl", "bootout", "${session()}/$AGENT"))
    else run(listOf("systemctl", "--user", "disable", SERVICE))
    if (!file.delete()) throw IOException("Can't delete $file")
    if (os == Os.Mac) connectedMarker.delete()
    else run(listOf("systemctl", "--user", "daemon-reload"))
  }

  private fun session() = "gui/${checked("id", "-u")}"

  private fun checked(vararg command: String): String {
    val result = run(command.toList())
    if (result.exitCode != 0)
      throw IOException("${command.joinToString(" ")}: ${result.output.trim()}")
    return result.output.trim()
  }

  companion object {
    /**
     * Null where Cadence can't offer it: on Windows, and when run from Gradle, which has no
     * installed app to open.
     */
    fun create(): DesktopOpenOnConnect? {
      val os = Os.current()
      val launcher = System.getProperty("jpackage.app-path")
      if (os == Os.Windows || launcher == null) return null
      val drives = UsbEjector(os)
      return DesktopOpenOnConnect(
        os,
        File(System.getProperty("user.home")),
        launcher,
        findDrive = { drives.find(listOf(it)) },
        run = ::runCommand,
      )
    }
  }
}

private const val AGENT = "ee.schimke.cadence.open-on-connect"
private const val SERVICE = "cadence-open-on-connect.service"

/**
 * launchd runs this whenever something is mounted or unmounted. `mount` answers without the
 * permission macOS wants for looking at the drive itself. The folder appears before the drive is
 * mounted on it, hence the wait. $1 is the drive, $2 the connected marker.
 */
internal val OPEN_ON_CONNECT_SCRIPT =
  """
  n=0
  until mount | grep -qF " on ${'$'}1 ("; do
    n=${'$'}((n + 1))
    if [ "${'$'}n" -ge 5 ]; then rm -f "${'$'}2"; exit 0; fi
    sleep 1
  done
  [ -e "${'$'}2" ] && exit 0
  touch "${'$'}2"
  open -b ee.schimke.cadence
  """
    .trimIndent()

internal fun launchAgent(root: String, marker: String): String {
  fun xml(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
  val arguments =
    listOf("/bin/sh", "-c", OPEN_ON_CONNECT_SCRIPT, "cadence", root, marker).joinToString("\n") {
      "    <string>${xml(it)}</string>"
    }
  return """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>Label</key>
  <string>$AGENT</string>
  <key>ProgramArguments</key>
  <array>
$arguments
  </array>
  <key>WatchPaths</key>
  <array>
    <string>/Volumes</string>
  </array>
  <key>RunAtLoad</key>
  <true/>
</dict>
</plist>
"""
}

/** Started by systemd each time [mountUnit] appears. systemd-run lets Cadence outlive it. */
internal fun systemdService(launcher: String, mountUnit: String): String {
  val quoted = launcher.replace("\\", "\\\\").replace("\"", "\\\"").replace("%", "%%")
  return """
    [Unit]
    Description=Open Cadence when the headphones connect

    [Service]
    Type=oneshot
    ExecStart=systemd-run --user --collect --quiet "${quoted.replace("$", "$$")}"

    [Install]
    WantedBy="$mountUnit"
    """
    .trimIndent() + "\n"
}
