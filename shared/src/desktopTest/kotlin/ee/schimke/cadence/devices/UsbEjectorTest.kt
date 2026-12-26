package ee.schimke.cadence.devices

import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.cadence.devices.UsbEjector.Os
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val EXTERNAL =
  "   Protocol:                  USB\n   Device Location:           External\n"
private const val INTERNAL =
  "   Protocol:                  Apple Fabric\n   Device Location:           Internal\n"

val UsbEjectorTest by testSuite {
  val swim = UsbVolume(Path.of("/run/media/me/SWIM"), "/dev/sdb1")

  test("linux unmounts the drive a folder is on") {
    val commands = mutableListOf<List<String>>()
    val ejector =
      UsbEjector(
        Os.Linux,
        mountOf = { swim },
        linuxUsbDevice = { it == "/dev/sdb1" },
        run = { CommandResult(0, "").also { _ -> commands += it } },
      )
    // A blank or unplugged target is passed over for the next folder.
    val found = ejector.find(listOf("", "/no/such/drive", System.getProperty("java.io.tmpdir")))
    assertEquals(swim, found)
    assertEquals("Ejected SWIM. You can unplug it now.", ejector.eject(swim))
    assertEquals(
      listOf("udisksctl", "unmount", "--no-user-interaction", "--block-device", "/dev/sdb1"),
      commands.single(),
    )
  }

  test("a folder on the computer's own disk is never ejectable") {
    val folder = Files.createTempDirectory("cadence-eject")
    try {
      assertNull(UsbEjector().find(listOf(folder.toString())))
    } finally {
      Files.delete(folder)
    }
  }

  test("mac offers only external volumes, and asks about each once") {
    var asked = 0
    fun ejector(root: String, info: String) =
      UsbEjector(
        Os.Mac,
        mountOf = { UsbVolume(Path.of(root), "/dev/disk4s1") },
        run = { CommandResult(0, info).also { asked++ } },
      )
    val paths = listOf(System.getProperty("java.io.tmpdir"))
    val external = ejector("/Volumes/SWIM", EXTERNAL)
    assertEquals("SWIM", external.find(paths)?.name)
    external.find(paths)
    assertEquals(1, asked)
    assertNull(ejector("/Volumes/Data", INTERNAL).find(paths))
    assertNull(ejector("/", EXTERNAL).find(paths))
  }

  test("windows ejects by drive letter") {
    var command = emptyList<String>()
    val ejector = UsbEjector(Os.Windows, run = { CommandResult(0, "").also { _ -> command = it } })
    ejector.eject(UsbVolume(Path.of("E:\\"), "SWIM"))
    assertContains(command.last(), "ParseName('E:').InvokeVerb('Eject')")
  }

  test("windows never takes a drive mounted in a folder for the drive around it") {
    fun found(root: String) =
      UsbEjector(
          Os.Windows,
          mountOf = { UsbVolume(Path.of(root), "SWIM") },
          windowsRemovable = { true },
        )
        .find(listOf(System.getProperty("java.io.tmpdir")))
    assertEquals("E:\\", found("E:\\")?.root.toString())
    assertNull(found("C:\\mnt\\swim"))
  }

  test("a failed eject never says the drive can be unplugged") {
    fun result(run: (List<String>) -> CommandResult) = UsbEjector(Os.Linux, run = run).eject(swim)
    assertContains(result { CommandResult(1, "target is busy") }, "in use")
    assertContains(result { CommandResult(1, "Not authorized") }, "Don't unplug it yet")
    assertContains(result { throw IOException("no udisksctl") }, "from your file manager")
  }

  test("sysfs tells usb drives from built-in ones") {
    val sys = Files.createTempDirectory("cadence-sys")
    try {
      val block = Files.createDirectories(sys.resolve("class"))
      // Any real /dev node resolves; only its sysfs location matters here.
      fun link(name: String, location: String) =
        Files.createSymbolicLink(
          block.resolve(name),
          Files.createDirectories(sys.resolve(location).resolve(name)),
        )
      link("null", "devices/pci0000:00/usb2/2-1/block/sdb")
      link("zero", "devices/pci0000:00/nvme/nvme0/nvme0n1")
      if (File("/dev/null").exists()) {
        assertTrue(isLinuxUsbDevice("/dev/null", block))
        assertFalse(isLinuxUsbDevice("/dev/zero", block))
      }
      assertFalse(isLinuxUsbDevice("tmpfs", block))
    } finally {
      sys.toFile().deleteRecursively()
    }
  }
}
