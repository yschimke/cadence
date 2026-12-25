package ee.schimke.cadence.widgets

import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.cadence.notifications.NotificationBody
import ee.schimke.cadence.notifications.NotificationIcon
import kotlin.test.assertTrue

/**
 * The height a notification body is held to: SystemUI's player takes every dp offered, so the
 * container must be about as tall as what the body draws, not the 256dp a custom body may have.
 */
val NotificationBodyHeightTest by testSuite {
  test("a download is far shorter than the cap") {
    val height = notificationBodyHeightDp(downloading, screenWidthDp = 411, fontScale = 1f)
    assertTrue(height in 90..130, "${height}dp")
  }

  test("a short note is shorter than a download") {
    assertTrue(
      notificationBodyHeightDp(ready, 411, 1f) < notificationBodyHeightDp(downloading, 411, 1f),
    )
  }

  test("larger text gets more room but stays under the cap") {
    val normal = notificationBodyHeightDp(downloading, 411, 1f)
    val large = notificationBodyHeightDp(downloading, 411, 1.3f)
    assertTrue(large > normal, "$normal → $large")
    assertTrue(large < 200, "${large}dp")
  }

  test("each listed line gets room") {
    val list =
      NotificationBody("3 new episodes ready", "Show: A\nShow: B\nShow: C", NotificationIcon.Done)
    val oneLine =
      NotificationBody("3 new episodes ready", "Show: A Show: B Show: C", NotificationIcon.Done)
    assertTrue(
      notificationBodyHeightDp(list, 411, 1f) >= notificationBodyHeightDp(oneLine, 411, 1f) + 36,
    )
  }
}

private val downloading =
  NotificationBody(
    "Downloading podcasts",
    "Downloading 1 of 2: Liverpool vs Man United and the most hopeful clubs after 10 games · 51%",
    NotificationIcon.Download,
    progress = 0.51f,
  )

private val ready = NotificationBody("Podcasts ready", "2 episodes", NotificationIcon.Done)
