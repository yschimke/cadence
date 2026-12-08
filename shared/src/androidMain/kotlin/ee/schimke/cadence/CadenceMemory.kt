package ee.schimke.cadence

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.app.MemoryBudgetManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import androidx.annotation.RequiresApi
import coil3.SingletonImageLoader
import ee.schimke.cadence.platform.Analytics
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * One reported window of [MemoryBudgetManager] over-budget callbacks: the first hit in a burst
 * emits immediately (`count = 1`, `windowSeconds = 0`), and subsequent hits aggregate with
 * exponential backoff so sustained pressure reports counts and peak usage without flooding
 * analytics.
 */
data class OverBudgetReport(
  val count: Int,
  val usageBytes: Long,
  val peakUsageBytes: Long,
  val budgetBytes: Long,
  val windowSeconds: Long,
) {
  val usageMb: Long
    get() = toMb(usageBytes)

  val peakUsageMb: Long
    get() = toMb(peakUsageBytes)

  val budgetMb: Long
    get() = toMb(budgetBytes)

  private fun toMb(bytes: Long): Long = if (bytes < 0L) -1L else bytes / (1024L * 1024L)
}

/**
 * Exponential-backoff aggregator for repeated over-budget callbacks (which Android may fire up to
 * once per second while over budget). Callers own threading (invoked on the dedicated budget
 * `HandlerThread`).
 */
class OverBudgetBackoff(
  private val initialBackoffMs: Long = DEFAULT_INITIAL_BACKOFF_MS,
  private val maxBackoffMs: Long = DEFAULT_MAX_BACKOFF_MS,
  private val resetAfterMs: Long = DEFAULT_RESET_AFTER_MS,
) {
  private var lastEmitMs: Long = UNSET
  private var lastHitMs: Long = UNSET
  private var currentBackoffMs: Long = initialBackoffMs
  private var pendingCount: Int = 0
  private var pendingPeakUsageBytes: Long = -1L
  private var lastUsageBytes: Long = -1L
  private var lastBudgetBytes: Long = -1L

  fun onHit(nowMs: Long, usageBytes: Long, budgetBytes: Long): List<OverBudgetReport> {
    if (lastEmitMs == UNSET || nowMs - lastHitMs >= resetAfterMs) {
      val reports = ArrayList<OverBudgetReport>(2)
      if (pendingCount > 0 && lastEmitMs != UNSET) {
        reports +=
          OverBudgetReport(
            count = pendingCount,
            usageBytes = lastUsageBytes,
            peakUsageBytes = pendingPeakUsageBytes,
            budgetBytes = lastBudgetBytes,
            windowSeconds = (nowMs - lastEmitMs).coerceAtLeast(0L) / 1000L,
          )
      }
      lastEmitMs = nowMs
      lastHitMs = nowMs
      currentBackoffMs = initialBackoffMs
      pendingCount = 0
      pendingPeakUsageBytes = -1L
      reports +=
        OverBudgetReport(
          count = 1,
          usageBytes = usageBytes,
          peakUsageBytes = usageBytes,
          budgetBytes = budgetBytes,
          windowSeconds = 0L,
        )
      return reports
    }

    val elapsedSinceEmit = (nowMs - lastEmitMs).coerceAtLeast(0L)
    if (elapsedSinceEmit < currentBackoffMs) {
      pendingCount++
      pendingPeakUsageBytes = maxOf(pendingPeakUsageBytes, usageBytes)
      lastUsageBytes = usageBytes
      lastBudgetBytes = budgetBytes
      lastHitMs = nowMs
      return emptyList()
    }

    val report =
      OverBudgetReport(
        count = pendingCount + 1,
        usageBytes = usageBytes,
        peakUsageBytes = maxOf(pendingPeakUsageBytes, usageBytes),
        budgetBytes = budgetBytes,
        windowSeconds = elapsedSinceEmit / 1000L,
      )
    lastEmitMs = nowMs
    lastHitMs = nowMs
    pendingCount = 0
    pendingPeakUsageBytes = -1L
    currentBackoffMs = (currentBackoffMs * 2L).coerceAtMost(maxBackoffMs)
    return listOf(report)
  }

  fun flushDelayMs(nowMs: Long): Long {
    if (pendingCount == 0 || lastEmitMs == UNSET) return 0L
    return (currentBackoffMs - (nowMs - lastEmitMs)).coerceAtLeast(0L)
  }

  fun flush(nowMs: Long): OverBudgetReport? {
    if (pendingCount == 0 || lastEmitMs == UNSET) return null
    val elapsedSinceEmit = (nowMs - lastEmitMs).coerceAtLeast(0L)
    val report =
      OverBudgetReport(
        count = pendingCount,
        usageBytes = lastUsageBytes,
        peakUsageBytes = pendingPeakUsageBytes,
        budgetBytes = lastBudgetBytes,
        windowSeconds = elapsedSinceEmit / 1000L,
      )
    lastEmitMs = nowMs
    pendingCount = 0
    pendingPeakUsageBytes = -1L
    currentBackoffMs =
      if (nowMs - lastHitMs >= resetAfterMs) initialBackoffMs
      else (currentBackoffMs * 2L).coerceAtMost(maxBackoffMs)
    return report
  }

  companion object {
    const val DEFAULT_INITIAL_BACKOFF_MS: Long = 60_000L
    const val DEFAULT_MAX_BACKOFF_MS: Long = 30L * 60_000L
    const val DEFAULT_RESET_AFTER_MS: Long = 10L * 60_000L
    private const val UNSET: Long = Long.MIN_VALUE
  }
}

/**
 * Releases rebuildable UI caches (decoded podcast artwork in Coil's memory cache) when the UI
 * leaves the screen, when the system sends trim callbacks (including Android 18's app-scoped
 * [ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW] / [ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL]),
 * or when [MemoryBudgetManager] reports the process is over budget on Android 17 QPR2+.
 *
 * Clearing on the last Activity's `onStop` is essential because Android does not dispatch
 * `TRIM_MEMORY_UI_HIDDEN` while `PodcastPlaybackService` (`mediaPlayback`), `SyncForegroundService`
 * (`dataSync`), or WorkManager's foreground worker keeps the main process elevated.
 */
object CadenceMemory {
  private const val PREFS_NAME = "cadence_exit_diagnostics"
  private const val KEY_LAST_TIMESTAMP = "last_reported_timestamp"
  private const val MAX_EXITS = 5

  // Stable integer values from Android 17 QPR2 (SDK 37.2) ApplicationExitInfo.
  const val REASON_MEMORY_LIMITER: Int = 17
  const val REASON_ANOMALY: Int = 18

  private val installed = AtomicBoolean()
  private val startedActivities = AtomicInteger()
  private val uiHasStarted = AtomicBoolean()

  fun install(application: Application) {
    if (!installed.compareAndSet(false, true)) return
    val app = application.applicationContext

    application.registerActivityLifecycleCallbacks(
      object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
          uiHasStarted.set(true)
          startedActivities.incrementAndGet()
        }

        override fun onActivityStopped(activity: Activity) {
          val remaining = startedActivities.decrementAndGet().coerceAtLeast(0)
          if (remaining == 0 && !activity.isChangingConfigurations) {
            clearUiCaches(app)
          }
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

        override fun onActivityResumed(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
      },
    )

    app.registerComponentCallbacks(
      object : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) {
          if (shouldTrimMemory(level)) clearUiCaches(app)
        }

        override fun onConfigurationChanged(newConfig: Configuration) = Unit

        @Deprecated("Deprecated in Java")
        override fun onLowMemory() {
          clearUiCaches(app)
        }
      },
    )

    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
        Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.CINNAMON_BUN_2
    ) {
      runCatching { installMemoryBudgetListener(app) }
    }
  }

  @RequiresApi(Build.VERSION_CODES_FULL.CINNAMON_BUN_2)
  private fun installMemoryBudgetListener(context: Context) {
    val manager = context.getSystemService(MemoryBudgetManager::class.java) ?: return
    val thread = HandlerThread("CadenceMemoryBudget").apply { start() }
    val handler = Handler(thread.looper)
    val backoff = OverBudgetBackoff()
    var flushScheduled = false
    val flushRunnable = Runnable {
      flushScheduled = false
      backoff.flush(SystemClock.elapsedRealtime())?.let(::logOverBudget)
    }
    manager.registerProcessOverBudgetListener(thread.looper) { budgetBytes ->
      clearUiCaches(context)
      val usageBytes = runCatching { manager.processCurrentUsageBytes }.getOrDefault(-1L)
      val nowMs = SystemClock.elapsedRealtime()
      val reports = backoff.onHit(nowMs, usageBytes, budgetBytes)
      if (reports.isNotEmpty()) {
        if (flushScheduled) {
          handler.removeCallbacks(flushRunnable)
          flushScheduled = false
        }
        reports.forEach(::logOverBudget)
      } else if (!flushScheduled) {
        val delayMs = backoff.flushDelayMs(nowMs)
        if (delayMs > 0L) {
          flushScheduled = true
          handler.postDelayed(flushRunnable, delayMs)
        }
      }
    }
  }

  private fun logOverBudget(report: OverBudgetReport) {
    runCatching {
      Analytics.current.event(
        "memory_over_budget",
        mapOf(
          "count" to report.count.toLong(),
          "usage_mb" to report.usageMb,
          "peak_usage_mb" to report.peakUsageMb,
          "budget_mb" to report.budgetMb,
          "window_s" to report.windowSeconds,
        ),
      )
    }
  }

  fun clearUiCaches(context: Context) {
    if (!uiHasStarted.get()) return
    runCatching { SingletonImageLoader.get(context).memoryCache?.clear() }
  }

  fun shouldTrimMemory(level: Int): Boolean =
    level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
      level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
      level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL

  /**
   * Reads [ActivityManager.getHistoricalProcessExitReasons] on a background thread and logs each
   * previously unseen memory- or anomaly-related termination once to [Analytics.current].
   */
  fun reportRecentMemoryExits(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    val am = context.getSystemService(ActivityManager::class.java) ?: return
    val exits =
      runCatching { am.getHistoricalProcessExitReasons(context.packageName, 0, MAX_EXITS) }
        .getOrNull() ?: return
    if (exits.isEmpty()) return

    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val lastReported = prefs.getLong(KEY_LAST_TIMESTAMP, 0L)
    var newest = lastReported

    exits.asReversed().forEach { info ->
      val ts = info.timestamp
      if (ts <= lastReported) return@forEach
      if (ts > newest) newest = ts
      val kind = classifyExitReason(info.reason, info.description) ?: return@forEach
      Analytics.current.event(
        "process_exit_memory",
        mapOf(
          "reason" to kind,
          "pss_kb" to info.pss,
          "rss_kb" to info.rss,
          "importance" to info.importance.toLong(),
          "status" to info.status.toLong(),
        ),
      )
    }

    if (newest > lastReported) {
      prefs.edit().putLong(KEY_LAST_TIMESTAMP, newest).apply()
    }
  }

  fun classifyExitReason(reason: Int, description: String?): String? =
    when (reason) {
      REASON_MEMORY_LIMITER -> "memory_limiter"
      REASON_ANOMALY -> "anomaly"
      ApplicationExitInfo.REASON_LOW_MEMORY -> "low_memory"
      ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "excessive_resource_usage"
      ApplicationExitInfo.REASON_OTHER ->
        if (description?.contains("MemoryLimiter", ignoreCase = true) == true) {
          "memory_limiter_legacy"
        } else {
          null
        }
      else -> null
    }
}
