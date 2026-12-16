package ee.schimke.cadence.podcasts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NewEpisodesNoticeTest {
  private fun episode(id: String, show: String = "Show", version: String = "v1") =
    Episode(
      backend = "rss",
      id = id,
      title = "Episode $id",
      audioUrl = "https://example.com/$id.mp3",
      durationMs = 1_800_000,
      revision = "r1",
      audioVersion = version,
      podcastTitle = show,
    )

  private fun manifest(episode: Episode) =
    Manifest(
      episode,
      Segmentation(),
      listOf(
        Section(
          "${episode.id}-${episode.audioVersion}",
          episode.key,
          episode.audioVersion,
          0,
          1_800_000,
          "f.m4a",
        ),
      ),
    )

  private fun state(vararg manifests: Manifest, target: String = "/headphones") =
    LocalPodcastState(
      library =
        PodcastLibrary(
          playlist = PlaylistSnapshot(name = "Up Next", episodes = manifests.map { it.episode }),
          manifests = manifests.toList(),
        ),
      readySectionIds = manifests.flatMap { it.sections }.map { it.id }.toSet(),
      target = target,
    )

  /** [now], with the headphones holding what [before] prepared. */
  private fun after(before: LocalPodcastState, now: LocalPodcastState) =
    now.copy(
      lastCopied = deviceManifest(before.library),
      copiedSectionIds = before.readySectionIds,
    )

  @Test
  fun listsTheEpisodesTheCopyAdds() {
    val now =
      after(
        state(manifest(episode("a"))),
        state(manifest(episode("a")), manifest(episode("b", "Other"))),
      )

    val notice = newEpisodesNotice(now, emptySet())!!

    assertEquals("New episode ready · 30m", notice.title)
    assertEquals("Other: Episode b", notice.text)
    assertEquals(setOf(episode("b").key), notice.episodeKeys)
  }

  @Test
  fun saysNothingWithoutNewEpisodes() {
    val copied = state(manifest(episode("a")))
    assertNull(newEpisodesNotice(after(copied, copied), emptySet()))
    // A new version of an episode already on the headphones is an update, not new listening.
    val updated = after(copied, state(manifest(episode("a", version = "v2"))))
    assertNull(newEpisodesNotice(updated, emptySet()))
  }

  @Test
  fun saysNothingAgainForEpisodesAlreadyAnnounced() {
    val now = state(manifest(episode("a")), manifest(episode("b")))
    val first = newEpisodesNotice(now, emptySet())!!
    assertNull(newEpisodesNotice(now, first.episodeKeys))

    val later = state(manifest(episode("a")), manifest(episode("b")), manifest(episode("c")))
    assertEquals(
      "3 new episodes ready · 1h 30m",
      newEpisodesNotice(later, first.episodeKeys)!!.title,
    )
  }

  @Test
  fun summarisesALongList() {
    val now = state(*(1..5).map { manifest(episode("$it")) }.toTypedArray())
    assertEquals(
      "Show: Episode 1\nShow: Episode 2\nand 3 more",
      newEpisodesNotice(now, emptySet())!!.text,
    )
  }

  @Test
  fun asksForSetupWithoutHeadphones() {
    val now = state(manifest(episode("a")), target = "")
    assertEquals(
      "Show: Episode a\nPlug in your headphones to finish setup",
      newEpisodesNotice(now, emptySet())!!.text,
    )
  }
}
