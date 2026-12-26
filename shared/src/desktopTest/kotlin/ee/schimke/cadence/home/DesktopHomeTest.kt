package ee.schimke.cadence.home

import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.cadence.LibraryEntry
import ee.schimke.cadence.LibraryPane
import ee.schimke.cadence.datastore.proto.SyncSource
import ee.schimke.cadence.libraryEntries
import ee.schimke.cadence.podcasts.DeviceEpisode
import ee.schimke.cadence.podcasts.DeviceManifest
import ee.schimke.cadence.podcasts.Episode
import ee.schimke.cadence.podcasts.LocalPodcastState
import ee.schimke.cadence.podcasts.PlaylistSnapshot
import ee.schimke.cadence.podcasts.PodcastLibrary
import ee.schimke.cadence.podcasts.StatusCardButton
import ee.schimke.cadence.shownPane
import kotlin.test.assertEquals
import kotlin.test.assertNull

private object Fixture {
  fun episode(id: String, version: String = "1") =
    Episode(
      "rss",
      id,
      id,
      "https://example.com/$id",
      60_000,
      revision = "1",
      audioVersion = version,
    )

  fun copied(episode: Episode) =
    DeviceEpisode("rss", episode.key, episode.title, episode.audioVersion, emptyList())

  val state =
    LocalPodcastState(
      library =
        PodcastLibrary(
          playlist =
            PlaylistSnapshot(
              name = "Swim",
              episodes = listOf("copied", "changed", "downloaded", "new").map { episode(it) },
            ),
          upcoming = listOf(episode("next")),
        ),
      downloadedEpisodeKeys = setOf(episode("copied").key, episode("downloaded").key),
      lastCopied =
        DeviceManifest(
          episodes = listOf(copied(episode("copied")), copied(episode("changed", version = "0"))),
        ),
    )
}

val DesktopHomeTest by testSuite {
  for ((id, place) in
    listOf(
      "copied" to EpisodePlace.OnHeadphones,
      "changed" to EpisodePlace.ToDownload,
      "downloaded" to EpisodePlace.Downloaded,
      "new" to EpisodePlace.ToDownload,
      "next" to EpisodePlace.Later,
    )) {
    test("an episode that is $id shows as $place") {
      assertEquals(place, Fixture.state.placeOf(Fixture.episode(id)))
    }
  }

  test("durations round up to whole minutes") {
    assertEquals("0 min", durationLabel(0))
    assertEquals("1 min", durationLabel(1))
    assertEquals("59 min", durationLabel(59 * 60_000L))
    assertEquals("1 h 2 min", durationLabel(62 * 60_000L))
  }

  test("a drive is named after where it is mounted") {
    assertEquals("SWIM PRO", volumeName("/media/me/SWIM PRO"))
    assertEquals("SWIM PRO", volumeName("/Volumes/SWIM PRO/"))
    assertEquals("E:", volumeName("E:\\"))
    assertNull(volumeName(""))
  }

  test("eject is offered once, last, and only when possible") {
    val step =
      listOf(StatusCardButton("eject", "Eject USB", true), StatusCardButton("sync", "Sync"))
    assertEquals(listOf("sync", "eject"), panelButtons(step, ejectable = true).map { it.id })
    assertEquals(listOf("sync"), panelButtons(step, ejectable = false).map { it.id })
  }

  test("the sidebar lists the playlist, new releases and folders") {
    val entries =
      libraryEntries(
        HomeViewModel.UiState(sources = listOf(SyncSource(id = "mixes", name = "Swim mixes"))),
        Fixture.state.copy(fresh = listOf(Fixture.episode("fresh"))),
      )
    assertEquals(
      listOf(
        LibraryEntry(LibraryPane.Playlist, "Swim", 4),
        LibraryEntry(LibraryPane.NewReleases, "New releases", 1),
        LibraryEntry(LibraryPane.Folder("mixes"), "Swim mixes"),
      ),
      entries,
    )
  }

  test("a list that is gone falls back to the first one left") {
    val folder = LibraryEntry(LibraryPane.Folder("a"), "A")
    val playlist = LibraryEntry(LibraryPane.Playlist, "Swim")
    assertEquals(folder.pane, shownPane(folder.pane, listOf(playlist, folder)))
    assertEquals(playlist.pane, shownPane(folder.pane, listOf(playlist)))
    assertEquals(folder.pane, shownPane(LibraryPane.Playlist, listOf(folder)))
    assertEquals(LibraryPane.Playlist, shownPane(folder.pane, emptyList()))
  }
}
