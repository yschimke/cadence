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
import android.os.HandlerThread
import androidx.annotation.RequiresApi
import coil3.SingletonImageLoader
import ee.schimke.cadence.platform.Analytics
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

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
    manager.registerProcessOverBudgetListener(thread.looper) { _ -> clearUiCaches(context) }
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
