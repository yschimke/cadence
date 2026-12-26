package ee.schimke.cadence.devices

import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.cadence.devices.UsbEjector.Os
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val LINUX_FILE = ".config/systemd/user/cadence-open-on-connect.service"
private const val MAC_FILE = "Library/LaunchAgents/ee.schimke.cadence.open-on-connect.plist"

/** A home folder, and an operating system that answers every command. */
private class Computer(os: Os) : AutoCloseable {
  val home: File = Files.createTempDirectory("cadence-home").toFile()
  val commands = mutableListOf<String>()
  var drive: UsbVolume? = UsbVolume(Path.of("/run/media/me/SWIM PRO"), "/dev/sdb1")
  var failing: String? = null
  val setting =
    DesktopOpenOnConnect(
      os,
      home,
      launcher = "/opt/cadence/bin/Cadence",
      findDrive = { drive },
      run = { command ->
        commands += command.joinToString(" ")
        when {
          failing?.let { it in command } == true -> CommandResult(1, "no")
          command[0] == "id" -> CommandResult(0, "501\n")
          command[0] == "systemd-escape" ->
            CommandResult(
              0,
              command.last().drop(1).replace("/", "-").replace(" ", "\\x20") + ".mount\n",
            )
          else -> CommandResult(0, "")
        }
      },
    )

  override fun close() {
    home.deleteRecursively()
  }
}

/** Runs the agent's script with stand-ins for the macOS tools; true when it opened Cadence. */
private fun runScript(folder: File, mounted: String, marker: File): Boolean {
  val opened = File(folder, "opened").apply { delete() }
  val tools = File(folder, "bin").apply { mkdirs() }
  mapOf(
      "mount" to "echo '$mounted'",
      "open" to "echo \"$@\" > '${opened.path}'",
      "sleep" to ":",
    )
    .forEach { (name, body) ->
      File(tools, name).apply { writeText("#!/bin/sh\n$body\n") }.setExecutable(true)
    }
  val process =
    ProcessBuilder(
        listOf(
          "/bin/sh",
          "-c",
          OPEN_ON_CONNECT_SCRIPT,
          "cadence",
          "/Volumes/SWIM PRO",
          marker.path,
        ),
      )
      .apply { environment()["PATH"] = "${tools.path}:${System.getenv("PATH")}" }
      .inheritIO()
      .start()
  assertTrue(process.waitFor(20, TimeUnit.SECONDS))
  return opened.exists().also {
    if (it) assertEquals("-b ee.schimke.cadence", opened.readText().trim())
  }
}

val DesktopOpenOnConnectTest by testSuite {
  test("linux starts Cadence with the drive's mount") {
    Computer(Os.Linux).use { computer ->
      assertFalse(computer.setting.isOn())
      assertNull(computer.setting.set(true, "/run/media/me/SWIM PRO"))
      assertTrue(computer.setting.isOn())
      val service = File(computer.home, LINUX_FILE).readText()
      assertContains(service, "WantedBy=\"run-media-me-SWIM\\x20PRO.mount\"\n")
      assertContains(service, "systemd-run --user --collect --quiet \"/opt/cadence/bin/Cadence\"\n")
      assertEquals(
        "systemctl --user reenable cadence-open-on-connect.service",
        computer.commands.last(),
      )

      assertNull(computer.setting.set(false, ""))
      assertFalse(computer.setting.isOn())
      assertContains(
        computer.commands,
        "systemctl --user disable cadence-open-on-connect.service",
      )
    }
  }

  test("it needs the headphones there to turn on, not to turn off") {
    Computer(Os.Linux).use { computer ->
      computer.setting.set(true, "")
      computer.drive = null
      assertNull(computer.setting.set(false, ""))
      assertNotNull(computer.setting.set(true, ""))
      assertFalse(computer.setting.isOn())
    }
  }

  test("a system that refuses leaves it off") {
    Computer(Os.Linux).use { computer ->
      computer.failing = "reenable"
      assertNotNull(computer.setting.set(true, ""))
      assertFalse(computer.setting.isOn())
    }
  }

  test("it follows the headphones to another drive only while on") {
    Computer(Os.Linux).use { computer ->
      computer.setting.refresh("")
      assertFalse(computer.setting.isOn())
      computer.setting.set(true, "")
      computer.commands.clear()
      computer.setting.refresh("")
      assertFalse(computer.commands.any { "reenable" in it }, "Nothing changed")
      computer.drive = UsbVolume(Path.of("/run/media/me/OTHER"), "/dev/sdb1")
      computer.setting.refresh("")
      assertContains(File(computer.home, LINUX_FILE).readText(), "run-media-me-OTHER.mount")
    }
  }

  test("macOS loads an agent that watches the drives") {
    Computer(Os.Mac).use { computer ->
      computer.drive = UsbVolume(Path.of("/Volumes/R&B <1>"), "/dev/disk4s1")
      assertNull(computer.setting.set(true, ""))
      val file = File(computer.home, MAC_FILE)
      assertEquals("launchctl bootstrap gui/501 ${file.path}", computer.commands.last())
      val xml =
        DocumentBuilderFactory.newInstance()
          .apply {
            setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
          }
          .newDocumentBuilder()
          .parse(file)
      val strings =
        xml.getElementsByTagName("string").let { nodes ->
          List(nodes.length) { nodes.item(it).textContent }
        }
      assertContains(strings, "/Volumes/R&B <1>")
      assertContains(strings, OPEN_ON_CONNECT_SCRIPT)
      // Cadence is open already, so loading the agent must not open it again.
      assertTrue(File(computer.home, ".cadence/headphones-connected").exists())

      assertNull(computer.setting.set(false, ""))
      assertFalse(file.exists())
      assertContains(
        computer.commands,
        "launchctl bootout gui/501/ee.schimke.cadence.open-on-connect",
      )
    }
  }

  test("the macOS script opens Cadence once each time the drive connects") {
    val folder = Files.createTempDirectory("cadence-script").toFile()
    try {
      val marker = File(folder, "connected")
      val swim = "/dev/disk4s1 on /Volumes/SWIM PRO (msdos, local)"
      val other = "/dev/disk5s1 on /Volumes/SWIM PRO 2 (msdos, local)"
      assertFalse(runScript(folder, other, marker))
      assertTrue(runScript(folder, swim, marker))
      assertFalse(runScript(folder, swim, marker), "Another drive came or went")
      assertFalse(runScript(folder, other, marker), "Unplugged")
      assertTrue(runScript(folder, swim, marker))
    } finally {
      folder.deleteRecursively()
    }
  }
}
