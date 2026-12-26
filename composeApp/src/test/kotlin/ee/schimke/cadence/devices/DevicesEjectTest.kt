package ee.schimke.cadence.devices

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

val DevicesEjectTest by testSuite {
  robolectricTestSuite<DevicesEjectTestContent>(
    "API 35",
    testConfig = TestConfig.robolectric { sdk = 35 },
  )
}

internal class DevicesEjectTestContent :
  RobolectricTestSuiteContent({
    test("opens internal storage settings when available") {
      val app = RuntimeEnvironment.getApplication()
      shadowOf(app).checkActivities(true)
      registerSettingsActivity(app, ".StorageSettings", Settings.ACTION_INTERNAL_STORAGE_SETTINGS)

      assertTrue(openStorageSettingsForEject(app))
      val started = shadowOf(app).nextStartedActivity
      assertEquals(Settings.ACTION_INTERNAL_STORAGE_SETTINGS, started.action)
    }

    test("falls back to memory card settings when internal storage unavailable") {
      val app = RuntimeEnvironment.getApplication()
      shadowOf(app).checkActivities(true)
      registerSettingsActivity(app, ".MemoryCardSettings", Settings.ACTION_MEMORY_CARD_SETTINGS)

      assertTrue(openStorageSettingsForEject(app))
      val started = shadowOf(app).nextStartedActivity
      assertEquals(Settings.ACTION_MEMORY_CARD_SETTINGS, started.action)
    }

    test("returns false when no settings activity handles intent") {
      val app = RuntimeEnvironment.getApplication()
      shadowOf(app).checkActivities(true)
      assertFalse(openStorageSettingsForEject(app))
    }

    test("opens cadences own notification access page") {
      val app = RuntimeEnvironment.getApplication()
      shadowOf(app).checkActivities(true)
      registerSettingsActivity(
        app,
        ".NotificationAccessDetails",
        Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS,
      )

      assertTrue(openNotificationAccessForEject(app))
      val started = shadowOf(app).nextStartedActivity
      assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, started.action)
      assertEquals(
        ComponentName(app, ee.schimke.cadence.bluetooth.NowPlayingNotificationListener::class.java)
          .flattenToString(),
        started.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME),
      )
    }
  })

private fun registerSettingsActivity(
  app: android.app.Application,
  className: String,
  action: String,
) {
  val pm = shadowOf(app.packageManager)
  val component = ComponentName("com.android.settings", className)
  pm.addActivityIfNotPresent(component)
  pm.addIntentFilterForActivity(
    component,
    IntentFilter(action).apply { addCategory(Intent.CATEGORY_DEFAULT) },
  )
}
