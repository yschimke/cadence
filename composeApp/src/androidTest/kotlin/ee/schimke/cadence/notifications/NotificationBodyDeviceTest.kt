package ee.schimke.cadence.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Posts each shape of Cadence notification through [CadenceNotifications.build], as the workers do,
 * and checks SystemUI keeps it: on Android 17 SystemUI cancels a notification whose Remote Compose
 * body it can't inflate ("Cannot add a nested view that has DrawInstructions") within a second.
 *
 * A screenshot of the open shade for each shape, and the inflation lines from logcat, land in the
 * test's additional output (`build/outputs/connected_android_test_additional_output`).
 */
@RunWith(AndroidJUnit4::class)
class NotificationBodyDeviceTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val context: Context = instrumentation.targetContext
  private val manager = context.getSystemService(NotificationManager::class.java)

  @Before
  fun setUp() {
    // Remote Compose bodies need Android 16; earlier versions post plain notifications.
    assumeTrue(Build.VERSION.SDK_INT >= 36)
    shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
    shell("logcat -c")
    manager.createNotificationChannel(
      NotificationChannel(CHANNEL, "Device test", NotificationManager.IMPORTANCE_DEFAULT),
    )
  }

  @After
  fun tearDown() {
    shell("cmd statusbar collapse")
    manager.cancelAll()
  }

  @Test
  fun textOnly() =
    check(
      "text",
      7001,
      body("3 episodes ready", "Plug in your headphones to copy them", NotificationIcon.Done),
    )

  @Test
  fun indeterminate() =
    check(
      "indeterminate",
      7004,
      body(
          "Preparing podcasts",
          "Cadence is preparing your podcasts while charging",
          NotificationIcon.Process,
        )
        .copy(indeterminate = true),
    )

  @Test
  fun withProgress() =
    check(
      "progress",
      7002,
      body("Downloading", "Episode 2 of 5", NotificationIcon.Download).copy(progress = 0.4f),
    )

  @Test
  fun withProgressAndCancel() =
    check(
      "progress-cancel",
      7003,
      body("Processing", "Trimming silence…", NotificationIcon.Process)
        .copy(
          progress = 0.7f,
          cancelIntent =
            PendingIntent.getBroadcast(
              context,
              1,
              Intent("ee.schimke.cadence.test.CANCEL").setPackage(context.packageName),
              PendingIntent.FLAG_IMMUTABLE,
            ),
        ),
    )

  @Test
  fun syncing() =
    check(
      "syncing",
      7005,
      body("Syncing files", "2026-10-28.mp3 (3/12)", NotificationIcon.Sync).copy(progress = 0.25f),
    )

  @Test
  fun longError() =
    check(
      "error",
      7006,
      body(
        "Download stopped",
        "Couldn't download “Tides of the Pacific”: the server sent an empty file. Try again to " +
          "retry the rest.",
        NotificationIcon.Error,
      ),
    )

  private fun body(
    title: String,
    text: String,
    icon: NotificationIcon = NotificationIcon.Download,
  ) = NotificationBody(title, text, icon, contentIntent = CadenceNotifications.openApp(context))

  private fun check(name: String, id: Int, body: NotificationBody) {
    val renderer = CadenceNotifications.renderer
    assertNotNull("the app sets a notification renderer at startup", renderer)
    val notification = runBlocking { CadenceNotifications.build(context, CHANNEL, id, body) }
    // Some Android 17 builds refuse a nested Remote Compose body, and the renderer then hands back
    // none: the notification posts plain, and what's left to check is that it posts and stays.
    val drawn = notification.bigContentView != null
    manager.notify(id, notification)

    shell("cmd statusbar expand-notifications")
    awaitShade(id, body.title)
    screenshot(name)
    val log =
      shell("logcat -d -s NotifContentInflater:* NotifInflation:* RemoteViews:* AndroidRuntime:E")
    File(outputDir(), "$name-logcat.txt").writeText(log)
    File(outputDir(), "$name-logcat-all.txt").writeText(shell("logcat -d"))
    File(outputDir(), "$name-dumpsys.txt").writeText(shell("dumpsys notification --noredact"))

    if (drawn) inApp(name, notification.bigContentView)

    assertTrue(
      "$name: SystemUI dropped the notification\n$log",
      manager.activeNotifications.any { it.id == id },
    )
    if (drawn)
      assertTrue("$name: SystemUI couldn't inflate the body\n$log", "DrawInstructions" !in log)
  }

  /** The same views played by this process's own player, to tell the document from SystemUI. */
  private fun inApp(name: String, views: android.widget.RemoteViews) {
    shell("cmd statusbar collapse")
    try {
      var attachedFrame: android.widget.FrameLayout? = null
      // The player's first frames, counted from the frame its views are added in.
      val frames = java.util.concurrent.CountDownLatch(FRAMES_DRAWN)
      androidx.test.core.app.ActivityScenario.launch(ee.schimke.cadence.MainActivity::class.java)
        .use { scenario ->
          scenario.onActivity { activity ->
            activity.window.decorView.viewTreeObserver.addOnDrawListener { frames.countDown() }
            val density = activity.resources.displayMetrics.density
            val frame = android.widget.FrameLayout(activity)
            frame.setBackgroundColor(android.graphics.Color.WHITE)
            frame.addView(views.apply(activity, frame))
            attachedFrame = frame
            activity.addContentView(
              frame,
              android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                (200 * density).toInt(),
                android.view.Gravity.CENTER,
              ),
            )
          }
          awaitDrawn(frames)
          screenshot("$name-inapp")
          // Detach the animated Remote Compose view before closing ActivityScenario, otherwise its
          // 60fps Choreographer loop keeps the main thread busy and hangs scenario.close().
          instrumentation.runOnMainSync {
            attachedFrame?.removeAllViews()
            (attachedFrame?.parent as? android.view.ViewGroup)?.removeView(attachedFrame)
          }
        }
    } catch (e: Throwable) {
      File(outputDir(), "$name-inapp-error.txt").writeText(e.stackTraceToString())
    }
  }

  /**
   * Waits for SystemUI to have dealt with notification [id]: its row shows [title] in the open
   * shade, or it was cancelled. SystemUI inflates off the main thread and cancels a body it can't
   * inflate within about half a second, so a row seen early is watched for [SETTLE_MS] more. With
   * no row to see (a shade outside the accessibility tree) this waits [SHADE_TIMEOUT_MS], the fixed
   * sleep it replaced.
   */
  private fun awaitShade(id: Int, title: String) {
    fun posted() = manager.activeNotifications.any { it.id == id }
    fun shown(): Boolean {
      val automation = instrumentation.uiAutomation
      val roots =
        runCatching { automation.windows.mapNotNull { it.root } }.getOrDefault(emptyList()) +
          listOfNotNull(runCatching { automation.rootInActiveWindow }.getOrNull())
      return roots.any { it.findAccessibilityNodeInfosByText(title).isNotEmpty() }
    }
    val deadline = System.currentTimeMillis() + SHADE_TIMEOUT_MS
    while (System.currentTimeMillis() < deadline && posted() && !shown()) Thread.sleep(POLL_MS)
    if (!posted() || !shown()) return
    val settled = System.currentTimeMillis() + SETTLE_MS
    while (System.currentTimeMillis() < settled && posted()) Thread.sleep(POLL_MS)
  }

  /** Waits for [frames] (the player's first frames), for at most [DRAW_TIMEOUT_MS]. */
  private fun awaitDrawn(frames: java.util.concurrent.CountDownLatch) {
    frames.await(DRAW_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
  }

  private fun screenshot(name: String) {
    val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
    File(outputDir(), "$name.png").outputStream().use {
      bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
    }
  }

  private fun outputDir(): File =
    (InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let(::File)
        ?: File(context.getExternalFilesDir(null), "notification-test"))
      .apply { mkdirs() }

  private fun shell(command: String): String =
    ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command),
      )
      .bufferedReader()
      .use { it.readText() }

  private companion object {
    const val CHANNEL = "device-test"
    const val SHADE_TIMEOUT_MS = 4_000L
    const val SETTLE_MS = 750L
    const val POLL_MS = 50L
    const val DRAW_TIMEOUT_MS = 3_000L
    const val FRAMES_DRAWN = 3
  }
}
