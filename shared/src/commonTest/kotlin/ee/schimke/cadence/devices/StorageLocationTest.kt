package ee.schimke.cadence.devices

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals

val StorageLocationTest by testSuite {
  test("whole usb drive") {
    assertEquals(
      StorageLocation("USB drive 1CFC-4AC3", null, removable = true),
      storageLocation("${tree}1CFC-4AC3%3A"),
    )
  }

  test("folder on a usb drive") {
    assertEquals(
      StorageLocation("USB drive 1CFC-4AC3", "Podcasts/Swim", removable = true),
      storageLocation("${tree}1CFC-4AC3%3APodcasts%2FSwim"),
    )
  }

  test("phone storage") {
    assertEquals(
      StorageLocation("Phone storage", "Music", removable = false),
      storageLocation("${tree}primary%3AMusic"),
    )
  }

  test("desktop folder") {
    assertEquals("SWIM", storageLocation("/Volumes/SWIM").drive)
  }
}

private val tree = "content://com.android.externalstorage.documents/tree/"
