package ee.schimke.cadence.analytics

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import ee.schimke.cadence.platform.Analytics
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.robolectric.RuntimeEnvironment

val CadenceFirebaseTest by testSuite {
  robolectricTestSuite<CadenceFirebaseTestContent>(
    "API 35",
    testConfig = TestConfig.robolectric { sdk = 35 },
  )
}

internal class CadenceFirebaseTestContent :
  RobolectricTestSuiteContent({

    /**
     * The SDK isn't on this classpath, as in local, PR and preview builds. Reflection over the
     * object's methods is what Robolectric does when it loads a class; a Firebase type in a
     * signature fails it with NoClassDefFoundError.
     */
    test("loads and installs nothing without the sdk") {
      CadenceFirebase::class.java.declaredMethods
      CadenceFirebase::class.java.declaredFields
      CadenceFirebase.install(RuntimeEnvironment.getApplication())
      assertEquals(Analytics.None, Analytics.current)
      assertTrue(CadenceFirebase.liverySinks().isEmpty())
    }
  })
