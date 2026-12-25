package ee.schimke.cadence.home

import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.cadence.podcasts.Episode
import ee.schimke.cadence.podcasts.LocalPodcastState
import ee.schimke.cadence.podcasts.Manifest
import ee.schimke.cadence.podcasts.PlaylistSnapshot
import ee.schimke.cadence.podcasts.PodcastLibrary
import ee.schimke.cadence.podcasts.Section
import ee.schimke.cadence.podcasts.Segmentation
import ee.schimke.cadence.podcasts.deviceManifest
import ee.schimke.cadence.podcasts.upToDateOnDevice
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

val HeadphoneSyncStepTest by testSuite {
  test("an empty source never copied is up to date rather than to prepare") {
    val empty =
      LocalPodcastState(
        library =
          PodcastLibrary(playlist = PlaylistSnapshot(name = "Swim", episodes = emptyList())),
        target = "content://drive",
      )
    assertEquals(HeadphoneSyncStep.UpToDate(true), headphoneSyncStep(empty, false, true))
  }

  test("first run asks for a source") {
    assertEquals(HeadphoneSyncStep.NoSource, headphoneSyncStep(LocalPodcastState(), false, false))
  }

  test("setup steps appear until the storage is chosen") {
    assertEquals(HeadphoneSyncStep.PlugInToSetUp, headphoneSyncStep(prepared, false, false))
    assertEquals(HeadphoneSyncStep.ChooseStorage, headphoneSyncStep(prepared, false, true))
  }

  test("daily routine moves from prepare to copy to up to date") {
    assertEquals(
      HeadphoneSyncStep.Prepare(pluggedIn = false),
      headphoneSyncStep(imported.copy(target = "t"), false, false),
    )
    val ready = prepared.copy(target = "t")
    assertEquals(
      HeadphoneSyncStep.ReadyToCopy(pluggedIn = true),
      headphoneSyncStep(ready, false, true),
    )
    val copied = ready.copy(copiedSectionIds = setOf("s1"))
    assertTrue(copied.upToDateOnDevice())
    assertEquals(
      HeadphoneSyncStep.UpToDate(pluggedIn = true),
      headphoneSyncStep(copied, false, true),
    )
  }

  test("copies on connect only when ready and not yet copied") {
    val ready = prepared.copy(target = "t")
    assertTrue(shouldCopyOnConnect(headphoneSyncStep(ready, false, true)))
    assertFalse(shouldCopyOnConnect(headphoneSyncStep(ready, false, false)))
    assertFalse(
      shouldCopyOnConnect(
        headphoneSyncStep(ready.copy(copiedSectionIds = setOf("s1")), false, true),
      ),
    )
    assertFalse(shouldCopyOnConnect(headphoneSyncStep(prepared, false, true)))
  }

  test("a sync that only deletes is still offered") {
    val synced =
      prepared.copy(
        target = "t",
        copiedSectionIds = setOf("s1"),
        lastCopied = deviceManifest(prepared.library),
      )
    assertTrue(synced.upToDateOnDevice())
    // The last episode leaves the playlist: nothing to copy, but it's still on the headphones.
    val emptied =
      synced.copy(
        library =
          PodcastLibrary(playlist = PlaylistSnapshot(name = "Up Next", episodes = emptyList())),
      )
    assertEquals(
      HeadphoneSyncStep.ReadyToCopy(pluggedIn = true),
      headphoneSyncStep(emptied, false, true),
    )
    val cleared = emptied.copy(lastCopied = deviceManifest(emptied.library))
    assertEquals(
      HeadphoneSyncStep.UpToDate(pluggedIn = true),
      headphoneSyncStep(cleared, false, true),
    )
  }

  test("folders only point at the folder copy") {
    assertEquals(
      HeadphoneSyncStep.Folders(pluggedIn = false),
      headphoneSyncStep(LocalPodcastState(), true, false),
    )
  }

  test("storage failures offer to choose storage again") {
    assertTrue(
      needsStorageChoice(
        "The headphone storage isn't available. Check it's plugged in and mounted, then try again.",
      ),
    )
    assertTrue(
      needsStorageChoice(
        "Cadence no longer has access to the headphone storage. Choose it again under Change headphone storage.",
      ),
    )
    assertFalse(
      needsStorageChoice("The headphones are full. Remove files from them, then try again."),
    )
  }
}

private val episode =
  Episode(
    backend = "rss",
    id = "1",
    title = "Episode",
    audioUrl = "https://example.com/1.mp3",
    durationMs = 60_000,
    revision = "r1",
    audioVersion = "v1",
  )

private val section = Section("s1", episode.key, "v1", 0, 60_000, "file.m4a")

private val imported =
  LocalPodcastState(
    library =
      PodcastLibrary(playlist = PlaylistSnapshot(name = "Up Next", episodes = listOf(episode))),
  )

private val prepared =
  imported.copy(
    library =
      imported.library.copy(
        manifests = listOf(Manifest(episode, Segmentation(), listOf(section))),
      ),
    readySectionIds = setOf("s1"),
  )
