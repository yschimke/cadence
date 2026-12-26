package ee.schimke.cadence.bluetooth

import android.Manifest
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Intent
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import ee.schimke.cadence.metro.AppGraphProvider
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * Android learns the headset's battery only after it has connected, and says so with a broadcast of
 * its own: the level has to appear then, and follow it, without a refresh.
 */
val HeadsetBatteryTest by testSuite {
  robolectricTestSuite<HeadsetBatteryTestContent>(
    "API 35",
    testConfig = TestConfig.robolectric { sdk = 35 },
  )
}

internal class HeadsetBatteryTestContent :
  RobolectricTestSuiteContent({
    test("level arriving after the connection is shown and followed") {
      shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
      val headset =
        app.getSystemService(BluetoothManager::class.java).adapter.getRemoteDevice(HEADSET)
      shadowOf(headset).setName("OpenSwim Pro")
      shadowOf(headset).setBatteryLevel(-1)
      val controller = (app as AppGraphProvider).appGraph.bluetoothController

      var state = BluetoothState()
      val scope = CoroutineScope(Dispatchers.Main.immediate)
      scope.launch { controller.state.collect { state = it } }
      try {
        send(
          Intent(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            .putExtra(BluetoothDevice.EXTRA_DEVICE, headset)
            .putExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_CONNECTED),
        )
        assertEquals(HEADSET, state.connectedDevice?.address)
        assertNull(state.connectedDevice?.batteryPercent)

        for (level in listOf(70, 55)) {
          shadowOf(headset).setBatteryLevel(level)
          send(
            Intent("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
              .putExtra(BluetoothDevice.EXTRA_DEVICE, headset),
          )
          assertEquals(level, state.connectedDevice?.batteryPercent)
        }
      } finally {
        scope.cancel()
      }
    }
  })

private const val HEADSET = "A4:C1:38:00:5A:02"

private val app
  get() = RuntimeEnvironment.getApplication()

private fun send(intent: Intent) {
  app.sendBroadcast(intent)
  shadowOf(app.mainLooper).idle()
}
