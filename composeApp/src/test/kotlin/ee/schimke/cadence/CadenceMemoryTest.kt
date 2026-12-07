package ee.schimke.cadence

import android.app.ApplicationExitInfo
import android.content.ComponentCallbacks2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CadenceMemoryTest {
  @Test
  fun shouldTrimMemoryRespondsToRunningLowCriticalUiHiddenAndBackground() {
    assertFalse(CadenceMemory.shouldTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
    assertTrue(CadenceMemory.shouldTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
    assertTrue(CadenceMemory.shouldTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
    assertTrue(CadenceMemory.shouldTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
    assertTrue(CadenceMemory.shouldTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND))
    assertTrue(CadenceMemory.shouldTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
  }

  @Test
  fun classifiesMemoryAndAnomalyExitReasons() {
    assertEquals(
      "memory_limiter",
      CadenceMemory.classifyExitReason(CadenceMemory.REASON_MEMORY_LIMITER, null),
    )
    assertEquals(
      "anomaly",
      CadenceMemory.classifyExitReason(CadenceMemory.REASON_ANOMALY, "binder leak"),
    )
    assertEquals(
      "low_memory",
      CadenceMemory.classifyExitReason(ApplicationExitInfo.REASON_LOW_MEMORY, null),
    )
    assertEquals(
      "excessive_resource_usage",
      CadenceMemory.classifyExitReason(ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE, null),
    )
    assertEquals(
      "memory_limiter_legacy",
      CadenceMemory.classifyExitReason(
        ApplicationExitInfo.REASON_OTHER,
        "MemoryLimiter:AnonSwap",
      ),
    )
    assertNull(CadenceMemory.classifyExitReason(ApplicationExitInfo.REASON_EXIT_SELF, null))
    assertNull(
      CadenceMemory.classifyExitReason(ApplicationExitInfo.REASON_OTHER, "package update"),
    )
  }
}
