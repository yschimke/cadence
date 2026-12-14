package ee.schimke.cadence.podcasts

import android.app.ForegroundServiceStartNotAllowedException
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ee.schimke.cadence.notifications.CadenceNotifications
import ee.schimke.cadence.notifications.NotificationBody
import ee.schimke.cadence.notifications.NotificationIcon
import androidx.work.*
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

private const val WORK = "podcasts-overnight"
private const val PREFS = "podcast-overnight"

fun scheduleOvernightPodcasts(context: Context) {
  val app = context.applicationContext
  val work = WorkManager.getInstance(app)
  if (!app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("enabled", true)) {
    work.cancelUniqueWork(WORK)
    return
  }
  val now = ZonedDateTime.now()
  var next = now.toLocalDate().atTime(2, 0).atZone(now.zone)
  if (!next.isAfter(now)) next = next.plusDays(1)
  val request =
    PeriodicWorkRequestBuilder<OvernightPodcastWorker>(24, TimeUnit.HOURS)
      .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
      .setConstraints(
        Constraints.Builder()
          .setRequiresCharging(true)
          .setRequiredNetworkType(NetworkType.UNMETERED)
          .build(),
      )
      .build()
  work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
}

@dev.zacsweers.metro.AssistedInject
class OvernightPodcastWorker(
  @dev.zacsweers.metro.Assisted context: Context,
  @dev.zacsweers.metro.Assisted params: WorkerParameters,
  private val podcastPlatform: AndroidPodcastPlatform,
) : CoroutineWorker(context, params) {
  override suspend fun doWork(): Result {
    if (ZonedDateTime.now().hour !in 0..6) return Result.success()
    val manager =
      applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    manager.createNotificationChannel(
      NotificationChannel(
        "podcast-preparation",
        "Podcast preparation",
        NotificationManager.IMPORTANCE_LOW,
      ),
    )
    // Plain: WorkManager parcels this into its foreground service's Intent, and Android 17 crashes
    // on a Remote Compose body nested there.
    val notification =
      CadenceNotifications.buildPlain(
        applicationContext,
        "podcast-preparation",
        NotificationBody(
          "Preparing podcasts",
          "Cadence is preparing your podcasts while charging",
          NotificationIcon.Process,
          indeterminate = true,
          contentIntent = CadenceNotifications.openApp(applicationContext),
        ),
      ) {
        setOngoing(true)
      }
    // At 2:00 the app is in the background, and Android 12+ refuses to start a foreground service
    // from there, which used to fail the whole run. Carry on as an ordinary job instead:
    // JobScheduler gives it about ten minutes, and a stopped preparation resumes on the retry.
    try {
      setForeground(
        if (Build.VERSION.SDK_INT >= 29)
          ForegroundInfo(9012, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(9012, notification),
      )
    } catch (_: ForegroundServiceStartNotAllowedException) {}
    val controller = podcastPlatform.controller()
    val ok = controller.run {
      if (!loaded.value) load()
      if (state.value.library.playlist != null) {
        if (canRefresh) refreshSource()
        prepare()
      }
    }
    if (ok) notifyReady(applicationContext, controller.state.value)
    return if (ok) Result.success() else Result.retry()
  }

  @dev.zacsweers.metro.AssistedFactory
  @ee.schimke.cadence.metro.WorkerKey(OvernightPodcastWorker::class)
  @dev.zacsweers.metro.ContributesIntoMap(dev.zacsweers.metro.AppScope::class)
  fun interface Factory : ee.schimke.cadence.metro.AssistedWorkerFactory {
    override fun create(context: Context, params: WorkerParameters): OvernightPodcastWorker
  }
}

internal const val READY_NOTIFICATION = 9014

/**
 * A silent morning note that episodes are waiting, so the routine is just "plug in". Cleared by
 * [AndroidPodcastPlatform.publishStatus] once the headphones hold them.
 */
private suspend fun notifyReady(context: Context, state: LocalPodcastState) {
  if (!state.readyForDevice() || state.upToDateOnDevice()) return
  val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
  if (!manager.areNotificationsEnabled()) return
  manager.createNotificationChannel(
    NotificationChannel("podcast-ready", "Podcasts ready", NotificationManager.IMPORTANCE_LOW),
  )
  val episodes = state.library.manifests.size
  val notification =
    CadenceNotifications.build(
      context,
      "podcast-ready",
      READY_NOTIFICATION,
      NotificationBody(
        "$episodes ${if (episodes == 1) "episode" else "episodes"} ready",
        if (state.target.isBlank()) "Plug in your headphones to finish setup"
        else "Plug in your headphones to copy them",
        NotificationIcon.Done,
        contentIntent = CadenceNotifications.openApp(context),
      ),
    ) {
      setAutoCancel(true)
    }
  manager.notify(READY_NOTIFICATION, notification)
}

@Composable
actual fun OvernightPodcastOptions() {
  val context = LocalContext.current.applicationContext
  val prefs = remember(context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
  var enabled by remember { mutableStateOf(prefs.getBoolean("enabled", true)) }
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Checkbox(
      enabled,
      onCheckedChange = {
        enabled = it
        prefs.edit().putBoolean("enabled", it).apply()
        scheduleOvernightPodcasts(context)
      },
    )
    Column {
      Text("Prepare overnight", style = MaterialTheme.typography.titleSmall)
      Text(
        "Around 2am while charging on Wi-Fi. You can still prepare now.",
        style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}
