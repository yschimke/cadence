package ee.schimke.cadence.devices

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.junit.jupiter.RobolectricExtension

@ExtendWith(RobolectricExtension::class)
@Config(sdk = [35])
class DevicesEjectTest {
  @Test
  fun opensInternalStorageSettingsWhenAvailable() {
    val app = RuntimeEnvironment.getApplication()
    shadowOf(app).checkActivities(true)
    registerSettingsActivity(app, ".StorageSettings", Settings.ACTION_INTERNAL_STORAGE_SETTINGS)

    assertTrue(openStorageSettingsForEject(app))
    val started = shadowOf(app).nextStartedActivity
    assertEquals(Settings.ACTION_INTERNAL_STORAGE_SETTINGS, started.action)
  }

  @Test
  fun fallsBackToMemoryCardSettingsWhenInternalStorageUnavailable() {
    val app = RuntimeEnvironment.getApplication()
    shadowOf(app).checkActivities(true)
    registerSettingsActivity(app, ".MemoryCardSettings", Settings.ACTION_MEMORY_CARD_SETTINGS)

    assertTrue(openStorageSettingsForEject(app))
    val started = shadowOf(app).nextStartedActivity
    assertEquals(Settings.ACTION_MEMORY_CARD_SETTINGS, started.action)
  }

  @Test
  fun returnsFalseWhenNoSettingsActivityHandlesIntent() {
    val app = RuntimeEnvironment.getApplication()
    shadowOf(app).checkActivities(true)
    assertFalse(openStorageSettingsForEject(app))
  }

  @Test
  fun opensCadencesOwnNotificationAccessPage() {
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
}
