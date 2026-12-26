package ee.schimke.cadence.home

import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.cadence.podcasts.Episode
import ee.schimke.cadence.podcasts.LocalPodcastState
import ee.schimke.cadence.podcasts.Manifest
import ee.schimke.cadence.podcasts.PlaylistSnapshot
import ee.schimke.cadence.podcasts.PodcastLibrary
import ee.schimke.cadence.podcasts.Section
import ee.schimke.cadence.podcasts.Segmentation
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val CONNECTION = "storage:/media/swim"

val HeadphoneAutoSyncTest by testSuite {
  test("a download while plugged in copies again after the first sync") {
    val sync = HeadphoneAutoSync()
    val first = prepared("1")
    assertTrue(sync.shouldCopy(CONNECTION, first))
    sync.attempted(CONNECTION, first)
    assertFalse(sync.shouldCopy(CONNECTION, first.copy(copiedSectionIds = setOf("s1"))))
    // Added but not downloaded yet, then downloaded and processed.
    assertFalse(sync.shouldCopy(CONNECTION, prepared("1", "2").copy(readySectionIds = setOf("s1"))))
    assertTrue(sync.shouldCopy(CONNECTION, prepared("1", "2")))
  }

  test("a failed copy isn't repeated until something changes") {
    val sync = HeadphoneAutoSync()
    val state = prepared("1")
    sync.attempted(CONNECTION, state)
    assertFalse(sync.shouldCopy(CONNECTION, state))
    assertTrue(sync.shouldCopy(CONNECTION, state.copy(target = "/media/other")))
    assertFalse(sync.shouldCopy(null, state))
    assertTrue(sync.shouldCopy(CONNECTION, state), "plugged in again")
  }

  test("removing an episode while plugged in waits for a tap") {
    val sync = HeadphoneAutoSync()
    sync.attempted(CONNECTION, prepared("1", "2"))
    assertFalse(sync.shouldCopy(CONNECTION, prepared("1")))
  }
}

private fun prepared(vararg ids: String): LocalPodcastState {
  val manifests = ids.map { id ->
    val episode =
      Episode(
        backend = "rss",
        id = id,
        title = "Episode $id",
        audioUrl = "https://example.com/$id.mp3",
        durationMs = 60_000,
        revision = "r1",
        audioVersion = "v1",
      )
    Manifest(
      episode,
      Segmentation(),
      listOf(Section("s$id", episode.key, "v1", 0, 60_000, "$id.m4a")),
    )
  }
  return LocalPodcastState(
    library =
      PodcastLibrary(
        playlist = PlaylistSnapshot(name = "Swim", episodes = manifests.map { it.episode }),
        manifests = manifests,
      ),
    readySectionIds = ids.map { "s$it" }.toSet(),
    target = "/media/swim",
  )
}
