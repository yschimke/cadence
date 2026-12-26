package ee.schimke.cadence.home

import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.cadence.podcasts.Episode
import ee.schimke.cadence.podcasts.LocalPodcastState
import ee.schimke.cadence.podcasts.PlaylistSnapshot
import ee.schimke.cadence.podcasts.PodcastLibrary
import ee.schimke.cadence.podcasts.PodcastSourceKind
import ee.schimke.cadence.podcasts.cloudSyncStatus
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

val SyncHeadlineTest by testSuite {
  test("preparing says how much is left to download first") {
    val step = HeadphoneSyncStep.Prepare(pluggedIn = false)
    assertEquals("1 to download", syncHeadline(step, cloudSyncStatus(imported, true, true)))
    // Where downloads aren't separate (the browser), processing is what's left.
    assertEquals("1 to process", syncHeadline(step, cloudSyncStatus(imported, true, false)))
    assertTrue(step.needsAttention)
  }

  test("copying and in sync read as one line") {
    val cloud = cloudSyncStatus(imported, true, true)
    assertEquals("Ready to sync", syncHeadline(HeadphoneSyncStep.ReadyToCopy(true), cloud))
    assertEquals(
      "Plug in to sync",
      syncHeadline(HeadphoneSyncStep.ReadyToCopy(false), cloud),
    )
    assertEquals("In sync", syncHeadline(HeadphoneSyncStep.UpToDate(false), cloud))
    assertFalse(HeadphoneSyncStep.UpToDate(true).needsAttention)
  }

  test("the source line names the service and list") {
    val line = syncSourceLine(cloudSyncStatus(imported, true, true))!!
    assertTrue(line.startsWith("Swim Series · "), line)
    assertFalse("checked" in line, line)
    assertNull(syncSourceLine(cloudSyncStatus(LocalPodcastState(), true, true)))
  }

  test("the card offers the steps buttons main action first") {
    val cloud = cloudSyncStatus(imported, true, true)
    fun ids(step: HeadphoneSyncStep, ejectable: Boolean = true, folders: Boolean = false) =
      statusButtons(step, cloud, ejectable, folders).map { it.id }
    assertEquals(listOf("sync"), ids(HeadphoneSyncStep.ReadyToCopy(true)))
    // Not plugged in: nothing to press yet.
    assertEquals(emptyList(), ids(HeadphoneSyncStep.ReadyToCopy(false)))
    assertEquals(listOf("download"), ids(HeadphoneSyncStep.Prepare(false)))
    assertEquals(listOf("eject", "sync-again"), ids(HeadphoneSyncStep.UpToDate(true)))
    assertEquals(listOf("sync-again"), ids(HeadphoneSyncStep.UpToDate(true), ejectable = false))
    // Preparing needs no headphones, so setup steps offer it too: first when it's all there is.
    assertEquals(listOf("download"), ids(HeadphoneSyncStep.PlugInToSetUp))
    assertEquals(listOf("storage", "download"), ids(HeadphoneSyncStep.ChooseStorage))
    val downloaded = imported.copy(downloadedEpisodeKeys = setOf(episode.key))
    val toProcess = cloudSyncStatus(downloaded, true, true)
    assertEquals(
      listOf("process"),
      statusButtons(HeadphoneSyncStep.PlugInToSetUp, toProcess, true, false).map { it.id },
    )
    // Nothing left to prepare: nothing to offer until the headphones are plugged in.
    val prepared = toProcess.copy(canDownload = false, canProcess = false)
    assertEquals(
      emptyList(),
      statusButtons(HeadphoneSyncStep.PlugInToSetUp, prepared, true, false).map { it.id },
    )
    // Folders sit beside the episode sync, once.
    assertEquals(
      listOf("sync", "folders"),
      ids(HeadphoneSyncStep.ReadyToCopy(true), folders = true),
    )
    assertEquals(listOf("folders"), ids(HeadphoneSyncStep.Folders(true), folders = true))
    assertTrue(
      statusButtons(HeadphoneSyncStep.ReadyToCopy(true), cloud, true, true).first().primary,
    )
  }

  test("a browser always offers to open the drive, since it can't see it plugged in") {
    val cloud = cloudSyncStatus(imported, true, true)
    fun buttons(step: HeadphoneSyncStep, folders: Boolean = false) =
      statusButtons(step, cloud, ejectable = false, syncFolders = folders, seesDrives = false)
    assertEquals(
      listOf("storage", "download"),
      buttons(HeadphoneSyncStep.PlugInToSetUp).map { it.id },
    )
    assertEquals(
      listOf("download", "storage"),
      buttons(HeadphoneSyncStep.Prepare(false)).map { it.id },
    )
    assertEquals(listOf("storage"), buttons(HeadphoneSyncStep.ReadyToCopy(false)).map { it.id })
    assertEquals(listOf("sync"), buttons(HeadphoneSyncStep.ReadyToCopy(true)).map { it.id })
    assertEquals(listOf("storage"), buttons(HeadphoneSyncStep.UpToDate(false)).map { it.id })
    assertEquals(
      listOf("folders"),
      buttons(HeadphoneSyncStep.Folders(false), folders = true).map { it.id },
    )
    // One filled button at most.
    listOf(
        HeadphoneSyncStep.PlugInToSetUp,
        HeadphoneSyncStep.Prepare(false),
        HeadphoneSyncStep.ReadyToCopy(false),
      )
      .forEach { step -> assertEquals(1, buttons(step).count { it.primary }) }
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

private val imported =
  LocalPodcastState(
    library =
      PodcastLibrary(
        playlist = PlaylistSnapshot(name = "Swim Series", episodes = listOf(episode)),
        source = PodcastSourceKind.PocketCasts,
      ),
    target = "content://drive",
  )
