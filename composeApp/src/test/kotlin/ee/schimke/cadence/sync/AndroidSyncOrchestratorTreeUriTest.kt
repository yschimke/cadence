package ee.schimke.cadence.sync

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.robolectric.RuntimeEnvironment

val AndroidSyncOrchestratorTreeUriTest by testSuite {
  robolectricTestSuite<AndroidSyncOrchestratorTreeUriTestContent>(
    "API 35",
    testConfig = TestConfig.robolectric { sdk = 35 },
  )
}

internal class AndroidSyncOrchestratorTreeUriTestContent :
  RobolectricTestSuiteContent({
    test("opens okio normalized content tree uri") {
      val context = RuntimeEnvironment.getApplication()
      val uri =
        AndroidSyncOrchestrator.resolveDeviceTreeUri(
          context,
          "content:/com.android.externalstorage.documents/tree/6072-C688%3A",
        )
      assertNotNull(uri)
      assertEquals(
        "content://com.android.externalstorage.documents/tree/6072-C688%3A/document/6072-C688%3A",
        uri.toString(),
      )
    }

    test("opens standard content tree uri") {
      val context = RuntimeEnvironment.getApplication()
      val uri =
        AndroidSyncOrchestrator.resolveDeviceTreeUri(
          context,
          "content://com.android.externalstorage.documents/tree/6072-C688%3A",
        )
      assertNotNull(uri)
      assertEquals(
        "content://com.android.externalstorage.documents/tree/6072-C688%3A/document/6072-C688%3A",
        uri.toString(),
      )
    }

    test("returns null instead of throwing for invalid tree uri") {
      val context = RuntimeEnvironment.getApplication()
      assertNull(AndroidSyncOrchestrator.resolveDeviceTreeUri(context, ""))
      assertNull(
        AndroidSyncOrchestrator.resolveDeviceTreeUri(
          context,
          "content://com.android.externalstorage.documents/document/6072-C688%3A",
        ),
      )
    }
  })
