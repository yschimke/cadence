package ee.schimke.cadence

import android.app.ApplicationExitInfo
import android.content.ComponentCallbacks2
import android.graphics.Canvas
import coil3.Image
import coil3.memory.MemoryCache
import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

val CadenceMemoryTest by testSuite {
  test("trim levels shrink when hidden and release in background or critical") {
    assertEquals(
      MemoryTrim.None,
      CadenceMemory.trimFor(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE),
    )
    assertEquals(
      MemoryTrim.Shrink,
      CadenceMemory.trimFor(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW),
    )
    assertEquals(
      MemoryTrim.Shrink,
      CadenceMemory.trimFor(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN),
    )
    assertEquals(
      MemoryTrim.Release,
      CadenceMemory.trimFor(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL),
    )
    assertEquals(
      MemoryTrim.Release,
      CadenceMemory.trimFor(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND),
    )
    assertEquals(
      MemoryTrim.Release,
      CadenceMemory.trimFor(ComponentCallbacks2.TRIM_MEMORY_COMPLETE),
    )
  }

  test("shrink halves what a partly filled cache holds and release empties it") {
    val cache = MemoryCache.Builder().maxSizeBytes(1_000L).strongReferencesEnabled(true).build()
    // A quarter full: trimming to half the capacity (500) would evict nothing.
    repeat(5) { cache[MemoryCache.Key("art$it")] = MemoryCache.Value(FakeImage(50L)) }
    assertEquals(250L, cache.size)

    CadenceMemory.trimCache(cache, MemoryTrim.None)
    assertEquals(250L, cache.size)

    CadenceMemory.trimCache(cache, MemoryTrim.Shrink)
    assertTrue(cache.size <= 125L, "size after shrink: ${cache.size}")
    assertTrue(cache.size > 0L, "shrink should keep the most recent artwork")

    CadenceMemory.trimCache(cache, MemoryTrim.Release)
    assertEquals(0L, cache.size)
  }

  test("release gate allows one release per interval across callbacks") {
    val gate = OverBudgetReleaseGate(minIntervalMs = 30_000L)
    // The first callback of a breach releases at once, even at time zero.
    assertTrue(gate.tryRelease(0L))
    // Android calls back about once a second while over budget: those are reported, not released.
    for (now in 1_000L..29_000L step 1_000L) assertFalse(gate.tryRelease(now), "at $now")
    assertTrue(gate.tryRelease(30_000L))
    assertFalse(gate.tryRelease(59_999L))
    // A breach long after the last release releases straight away.
    assertTrue(gate.tryRelease(600_000L))
  }

  test("release gate defaults to thirty seconds") {
    val gate = OverBudgetReleaseGate()
    assertTrue(gate.tryRelease(5_000L))
    assertFalse(gate.tryRelease(5_000L + OverBudgetReleaseGate.DEFAULT_MIN_INTERVAL_MS - 1))
    assertTrue(gate.tryRelease(5_000L + OverBudgetReleaseGate.DEFAULT_MIN_INTERVAL_MS))
  }

  test("over budget backoff keeps its scope on every report") {
    val mb = 1024L * 1024L
    val backoff = OverBudgetBackoff(BudgetScope.Package, initialBackoffMs = 60_000L)
    assertEquals(BudgetScope.Package, backoff.onHit(0L, 130 * mb, 128 * mb).single().scope)
    assertEquals(emptyList(), backoff.onHit(1_000L, 131 * mb, 128 * mb))
    assertEquals(BudgetScope.Package, backoff.flush(60_000L)?.scope)
    assertEquals("package", BudgetScope.Package.key)
    assertEquals("process", BudgetScope.Process.key)
  }

  test("classifies memory and anomaly exit reasons") {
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

  test("over budget backoff emits first immediately then backs off with window counts and resets") {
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
          scope = BudgetScope.Process,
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
        scope = BudgetScope.Process,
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

  test("over budget backoff resets after quiet even with pending hits in long window") {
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
          scope = BudgetScope.Process,
          count = 1,
          usageBytes = 150 * mb,
          peakUsageBytes = 150 * mb,
          budgetBytes = 128 * mb,
          windowSeconds = 610L,
        ),
        OverBudgetReport(
          scope = BudgetScope.Process,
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

private class FakeImage(override val size: Long) : Image {
  override val width: Int = 1
  override val height: Int = 1
  override val shareable: Boolean = true

  override fun draw(canvas: Canvas) = Unit
}
