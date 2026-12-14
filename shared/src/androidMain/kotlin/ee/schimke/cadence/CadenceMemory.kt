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
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import ee.schimke.cadence.platform.Analytics
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Which [MemoryBudgetManager] budget a callback came from. Manifest `<memory-budget>` clauses under
 * `<application>` set the **package** budget (the UID cgroup's `memory.high`); a clause under
 * `<processes>`, a runtime `setProcessBudgetBytes` or `am memory-limiter manual -p` sets a
 * **process** budget. Each has its own listener, so [CadenceMemory] registers both: with only the
 * process listener, the release manifest's budgets never reach the caches.
 */
enum class BudgetScope {
  Package,
  Process;

  /** Analytics value: `package` or `process`. */
  val key: String
    get() = name.lowercase()
}

/**
 * One reported window of [MemoryBudgetManager] over-budget callbacks: the first hit in a burst
 * emits immediately (`count = 1`, `windowSeconds = 0`), and subsequent hits aggregate with
 * exponential backoff so sustained pressure reports counts and peak usage without flooding
 * analytics.
 */
data class OverBudgetReport(
  val scope: BudgetScope,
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
 * once per second while over budget), one per [BudgetScope]. Callers own threading (invoked on the
 * dedicated budget `HandlerThread`).
 */
class OverBudgetBackoff(
  private val scope: BudgetScope = BudgetScope.Process,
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
            scope = scope,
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
          scope = scope,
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
        scope = scope,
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
        scope = scope,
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
 * Gates the release an over-budget callback triggers. Android calls back up to once a second while
 * the app stays over budget (the 37.2 Canary and Android 18 Beta 1 hold the budget and keep calling
 * rather than raising it); once the caches are empty, releasing again only throws away what the
 * next frames decoded. A release runs at most once per [minIntervalMs], across both
 * [BudgetScope]s; the callbacks in between are still reported. Callers own threading (the budget
 * `HandlerThread`).
 */
class OverBudgetReleaseGate(private val minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS) {
  private var lastReleaseMs: Long = UNSET

  /** True when a release should run at [nowMs], recording it. */
  fun tryRelease(nowMs: Long): Boolean {
    if (lastReleaseMs != UNSET && nowMs - lastReleaseMs < minIntervalMs) return false
    lastReleaseMs = nowMs
    return true
  }

  companion object {
    const val DEFAULT_MIN_INTERVAL_MS: Long = 30_000L
    private const val UNSET: Long = Long.MIN_VALUE
  }
}

/** What [CadenceMemory] does with its rebuildable caches for a trim level. */
enum class MemoryTrim {
  /** Keep everything. */
  None,

  /** Keep about half: the UI is out of view, or the running process is under soft pressure. */
  Shrink,

  /** Drop everything: the process is in the background LRU list, critical, or over budget. */
  Release,
}

/**
 * Gives back rebuildable UI caches (decoded podcast artwork in Coil's memory cache) when the system
 * asks: trim callbacks (including Android 18's app-scoped
 * [ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW] / [ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL]),
 * or [MemoryBudgetManager] reporting the package or the process over budget on Android 17 QPR2+.
 *
 * - [ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN] or [ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW]:
 *   [MemoryTrim.Shrink], so a brief app switch comes back to the artwork it left without
 *   re-decoding all of it.
 * - [ComponentCallbacks2.TRIM_MEMORY_BACKGROUND] and above,
 *   [ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL], `onLowMemory`, or an over-budget callback:
 *   [MemoryTrim.Release]. Over-budget releases go through [OverBudgetReleaseGate].
 *
 * Android does not send `TRIM_MEMORY_UI_HIDDEN` while `PodcastPlaybackService` (`mediaPlayback`),
 * `SyncForegroundService` (`dataSync`) or WorkManager's foreground worker keeps the process
 * elevated. So when the last Activity stops and no `UI_HIDDEN` (or stronger) trim has followed
 * within [HIDDEN_FALLBACK_MS], the caches are released anyway. Waiting rather than releasing on
 * every stop keeps brief switches warm.
 */
object CadenceMemory {
  private const val PREFS_NAME = "cadence_exit_diagnostics"
  private const val KEY_LAST_TIMESTAMP = "last_reported_timestamp"
  private const val MAX_EXITS = 5
  private const val TAG = "CadenceMemory"

  /** How long after the last Activity stops to wait for `UI_HIDDEN` before releasing anyway. */
  const val HIDDEN_FALLBACK_MS: Long = 10_000L

  // Stable integer values from Android 17 QPR2 (SDK 37.2) ApplicationExitInfo.
  const val REASON_MEMORY_LIMITER: Int = 17
  const val REASON_ANOMALY: Int = 18

  private val installed = AtomicBoolean()
  private val startedActivities = AtomicInteger()
  private val uiHasStarted = AtomicBoolean()
  private val hiddenTrimSinceStop = AtomicBoolean()

  fun install(application: Application) {
    if (!installed.compareAndSet(false, true)) return
    val app = application.applicationContext
    val mainHandler = Handler(Looper.getMainLooper())
    val hiddenFallback = Runnable {
      if (startedActivities.get() == 0 && !hiddenTrimSinceStop.get()) {
        applyTrim(app, MemoryTrim.Release)
      }
    }

    application.registerActivityLifecycleCallbacks(
      object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
          uiHasStarted.set(true)
          startedActivities.incrementAndGet()
          mainHandler.removeCallbacks(hiddenFallback)
        }

        override fun onActivityStopped(activity: Activity) {
          val remaining = startedActivities.decrementAndGet().coerceAtLeast(0)
          if (remaining == 0 && !activity.isChangingConfigurations) {
            hiddenTrimSinceStop.set(false)
            mainHandler.removeCallbacks(hiddenFallback)
            mainHandler.postDelayed(hiddenFallback, HIDDEN_FALLBACK_MS)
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
          if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) hiddenTrimSinceStop.set(true)
          applyTrim(app, trimFor(level))
        }

        override fun onConfigurationChanged(newConfig: Configuration) = Unit

        @Deprecated("Deprecated in Java")
        override fun onLowMemory() {
          applyTrim(app, MemoryTrim.Release)
        }
      },
    )

    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
        Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.CINNAMON_BUN_2
    ) {
      runCatching { installMemoryBudgetListeners(app) }
    }
  }

  @RequiresApi(Build.VERSION_CODES_FULL.CINNAMON_BUN_2)
  private fun installMemoryBudgetListeners(context: Context) {
    val manager = context.getSystemService(MemoryBudgetManager::class.java) ?: return
    val thread = HandlerThread("CadenceMemoryBudget").apply { start() }
    val handler = Handler(thread.looper)
    val gate = OverBudgetReleaseGate()
    val onBreach = {
      if (gate.tryRelease(SystemClock.elapsedRealtime())) applyTrim(context, MemoryTrim.Release)
    }
    // The release manifest's <application> clauses: the package budget.
    listenForBudget(
      handler,
      OverBudgetBackoff(BudgetScope.Package),
      register = manager::registerPackageOverBudgetListener,
      usageBytes = { manager.packageCurrentUsageBytes },
      onBreach = onBreach,
    )
    // Runtime and `am memory-limiter manual -p` budgets: this process's.
    listenForBudget(
      handler,
      OverBudgetBackoff(BudgetScope.Process),
      register = manager::registerProcessOverBudgetListener,
      usageBytes = { manager.processCurrentUsageBytes },
      onBreach = onBreach,
    )
  }

  @RequiresApi(Build.VERSION_CODES_FULL.CINNAMON_BUN_2)
  private fun listenForBudget(
    handler: Handler,
    backoff: OverBudgetBackoff,
    register: (Looper, MemoryBudgetManager.OnOverBudgetListener) -> Unit,
    usageBytes: () -> Long,
    onBreach: () -> Unit,
  ) {
    var flushScheduled = false
    val flushRunnable = Runnable {
      flushScheduled = false
      backoff.flush(SystemClock.elapsedRealtime())?.let(::logOverBudget)
    }
    // Register from the listener's own thread, inside runCatching: a failure there (no per-app
    // memory cgroup, say) leaves the app without the listener instead of killing the budget thread.
    handler.post {
      runCatching {
        register(handler.looper) { budgetBytes ->
          onBreach()
          val usage = runCatching(usageBytes).getOrDefault(-1L)
          val nowMs = SystemClock.elapsedRealtime()
          val reports = backoff.onHit(nowMs, usage, budgetBytes)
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
    }
  }

  private fun logOverBudget(report: OverBudgetReport) {
    // One line per reported window (already backed off), so a local build without Firebase still
    // shows the callback reached the app: `adb logcat -s CadenceMemory`.
    Log.i(
      TAG,
      "over ${report.scope.key} budget: ${report.count}x, usage ${report.usageMb} MB " +
        "(peak ${report.peakUsageMb}) of ${report.budgetMb} MB over ${report.windowSeconds} s",
    )
    runCatching {
      Analytics.current.event(
        "memory_over_budget",
        mapOf(
          "scope" to report.scope.key,
          "count" to report.count.toLong(),
          "usage_mb" to report.usageMb,
          "peak_usage_mb" to report.peakUsageMb,
          "budget_mb" to report.budgetMb,
          "window_s" to report.windowSeconds,
        ),
      )
    }
  }

  /** What to do with the caches for an `onTrimMemory` [level]. */
  fun trimFor(level: Int): MemoryTrim =
    when {
      level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> MemoryTrim.Release
      level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> MemoryTrim.Shrink
      else -> MemoryTrim.None
    }

  /**
   * Applies [trim] to Coil's memory cache. A process whose UI never started (widgets, workers,
   * services) has decoded no artwork, so it isn't made to create the image loader just to empty it.
   */
  fun applyTrim(context: Context, trim: MemoryTrim) {
    if (trim == MemoryTrim.None || !uiHasStarted.get()) return
    runCatching { SingletonImageLoader.get(context).memoryCache?.let { trimCache(it, trim) } }
  }

  /**
   * [MemoryTrim.Shrink] keeps about half of what [cache] holds now (not half its capacity, which
   * frees nothing while the cache is less than half full); [MemoryTrim.Release] empties it.
   */
  fun trimCache(cache: MemoryCache, trim: MemoryTrim) {
    when (trim) {
      MemoryTrim.Shrink -> cache.trimToSize(cache.size / 2)
      MemoryTrim.Release -> cache.clear()
      MemoryTrim.None -> Unit
    }
  }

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
