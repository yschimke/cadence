package ee.schimke.cadence.devices

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.robolectric.Shadows.shadowOf

val UsbEjectTest by testSuite {
  robolectricTestSuite<UsbEjectTestContent>(
    "API 35",
    testConfig = TestConfig.robolectric { sdk = 35 },
  )
}

internal class UsbEjectTestContent :
  RobolectricTestSuiteContent({
    test("recognises the systems drive notification") {
      assertTrue(UsbEject.isUsbStorageNotification("DSK", null))
      assertTrue(UsbEject.isUsbStorageNotification(null, "public:8,1"))
      assertFalse(UsbEject.isUsbStorageNotification("media", "now-playing"))
      assertFalse(UsbEject.isUsbStorageNotification(null, null))
    }

    test("picks only the eject action") {
      val explore = action("Explore")
      val eject = action("Eject")
      assertEquals(eject, UsbEject.findEjectAction(arrayOf(explore, eject), null))
      assertNull(UsbEject.findEjectAction(arrayOf(explore), null))
      assertNull(UsbEject.findEjectAction(null, "Eject"))
    }

    test("matches the systems translated label") {
      val explore = action("Entdecken")
      val eject = action("Auswerfen")
      assertEquals(eject, UsbEject.findEjectAction(arrayOf(explore, eject), "Auswerfen"))
    }

    test("ejects only when exactly one drive notification matches") {
      val eject = action("Eject")
      val usb = UsbEject.Candidate("DSK", "public:8,1", arrayOf(action("Explore"), eject))
      val card = UsbEject.Candidate("DSK", "public:179,64", arrayOf(action("Eject")))
      val media = UsbEject.Candidate("media", "now-playing", arrayOf(action("Eject")))
      assertEquals(listOf(eject), UsbEject.ejectActions(listOf(media, usb), null))
      // An SD card beside the headphones: two drives, so neither is picked.
      assertEquals(2, UsbEject.ejectActions(listOf(usb, card), null).size)
      assertEquals(emptyList(), UsbEject.ejectActions(listOf(media), null))
    }

    test("reports no listener when nothing is listening") {
      val outcomes = mutableListOf<UsbEject.Outcome>()
      UsbEject.requestEject(app) { outcomes += it }
      shadowOf(android.os.Looper.getMainLooper()).idle()
      // Without notification access there's nothing to rebind, so it answers at once.
      assertEquals(listOf(UsbEject.Outcome.NoListener), outcomes)
    }

    test("asks a disconnected listener to rebind then asks again") {
      val listener =
        android.content.ComponentName(
          app,
          ee.schimke.cadence.bluetooth.NowPlayingNotificationListener::class.java,
        )
      shadowOf(app.getSystemService(android.app.NotificationManager::class.java))
        .setNotificationListenerAccessGranted(listener, true)
      val outcomes = mutableListOf<UsbEject.Outcome>()
      UsbEject.requestEject(app) { outcomes += it }
      val looper = shadowOf(android.os.Looper.getMainLooper())
      looper.idle()
      // Access is on but nothing answered: it waits for a rebind instead of giving up.
      assertEquals(emptyList(), outcomes)
      looper.idleFor(java.time.Duration.ofSeconds(2))
      assertEquals(listOf(UsbEject.Outcome.NoListener), outcomes)
    }
  })

private val app: android.app.Application
  get() = org.robolectric.RuntimeEnvironment.getApplication()

private fun action(title: String): Notification.Action =
  Notification.Action.Builder(
      null,
      title,
      PendingIntent.getBroadcast(app, 0, Intent("x"), PendingIntent.FLAG_IMMUTABLE),
    )
    .build()
