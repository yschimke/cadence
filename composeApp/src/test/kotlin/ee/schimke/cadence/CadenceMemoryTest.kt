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

  @Test
  fun overBudgetBackoffEmitsFirstImmediatelyThenBacksOffWithWindowCountsAndResets() {
    val mb = 1024L * 1024L
    val backoff =
      OverBudgetBackoff(
        initialBackoffMs = 60_000L,
        maxBackoffMs = 240_000L,
        resetAfterMs = 600_000L,
      )

    val first = backoff.onHit(nowMs = 1_000L, usageBytes = 130 * mb, budgetBytes = 128 * mb)
    assertEquals(
      listOf(
        OverBudgetReport(
          count = 1,
          usageBytes = 130 * mb,
          peakUsageBytes = 130 * mb,
          budgetBytes = 128 * mb,
          windowSeconds = 0L,
        ),
      ),
      first,
    )
    assertEquals(0L, backoff.flushDelayMs(1_000L))

    assertEquals(
      emptyList(),
      backoff.onHit(nowMs = 11_000L, usageBytes = 140 * mb, budgetBytes = 128 * mb),
    )
    assertEquals(50_000L, backoff.flushDelayMs(11_000L))
    assertEquals(
      emptyList(),
      backoff.onHit(nowMs = 25_000L, usageBytes = 155 * mb, budgetBytes = 128 * mb),
    )
    assertEquals(
      emptyList(),
      backoff.onHit(nowMs = 40_000L, usageBytes = 135 * mb, budgetBytes = 128 * mb),
    )

    val flushed = backoff.flush(nowMs = 61_000L)
    assertEquals(
      OverBudgetReport(
        count = 3,
        usageBytes = 135 * mb,
        peakUsageBytes = 155 * mb,
        budgetBytes = 128 * mb,
        windowSeconds = 60L,
      ),
      flushed,
    )
    assertNull(backoff.flush(nowMs = 61_000L))

    assertEquals(
      emptyList(),
      backoff.onHit(nowMs = 101_000L, usageBytes = 142 * mb, budgetBytes = 128 * mb),
    )
    assertEquals(80_000L, backoff.flushDelayMs(101_000L))

    val nextWindow = backoff.onHit(nowMs = 181_000L, usageBytes = 150 * mb, budgetBytes = 128 * mb)
    assertEquals(1, nextWindow.size)
    assertEquals(2, nextWindow.single().count)
    assertEquals(120L, nextWindow.single().windowSeconds)

    assertEquals(
      emptyList(),
      backoff.onHit(nowMs = 200_000L, usageBytes = 145 * mb, budgetBytes = 128 * mb),
    )
    assertEquals(1, backoff.flush(nowMs = 421_000L)?.count)

    val fresh = backoff.onHit(nowMs = 1_100_000L, usageBytes = 132 * mb, budgetBytes = 128 * mb)
    assertEquals(1, fresh.size)
    assertEquals(1, fresh.single().count)
    assertEquals(0L, fresh.single().windowSeconds)
  }

  @Test
  fun overBudgetBackoffResetsAfterQuietEvenWithPendingHitsInLongWindow() {
    val mb = 1024L * 1024L
    val backoff =
      OverBudgetBackoff(
        initialBackoffMs = 60_000L,
        maxBackoffMs = 1_800_000L,
        resetAfterMs = 600_000L,
      )

    var now = 0L
    assertEquals(1, backoff.onHit(now, 130 * mb, 128 * mb).size)
    for (windowMs in listOf(60_000L, 120_000L, 240_000L, 480_000L)) {
      now += windowMs
      assertEquals(1, backoff.onHit(now, 130 * mb, 128 * mb).size)
    }

    val emitAt = now
    assertEquals(emptyList(), backoff.onHit(emitAt + 5_000L, 150 * mb, 128 * mb))
    assertEquals(955_000L, backoff.flushDelayMs(emitAt + 5_000L))

    val renewedAt = emitAt + 610_000L
    val reports = backoff.onHit(renewedAt, 135 * mb, 128 * mb)
    assertEquals(
      listOf(
        OverBudgetReport(
          count = 1,
          usageBytes = 150 * mb,
          peakUsageBytes = 150 * mb,
          budgetBytes = 128 * mb,
          windowSeconds = 610L,
        ),
        OverBudgetReport(
          count = 1,
          usageBytes = 135 * mb,
          peakUsageBytes = 135 * mb,
          budgetBytes = 128 * mb,
          windowSeconds = 0L,
        ),
      ),
      reports,
    )

    assertEquals(emptyList(), backoff.onHit(renewedAt + 10_000L, 140 * mb, 128 * mb))
    assertEquals(50_000L, backoff.flushDelayMs(renewedAt + 10_000L))
  }
}
