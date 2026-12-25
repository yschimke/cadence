package ee.schimke.cadence.podcasts

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*

val PodcastTest by
  testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    test("automatic match requires one compatible headset and volume and respects removal") {
      assertEquals("a", automaticHeadphoneCandidate(true, 1, listOf("a"), false))
      assertNull(automaticHeadphoneCandidate(false, 1, listOf("a"), false))
      assertNull(automaticHeadphoneCandidate(true, 2, listOf("a"), false))
      assertNull(automaticHeadphoneCandidate(true, 1, listOf("a", "b"), false))
      assertNull(automaticHeadphoneCandidate(true, 1, listOf("a"), true))
    }

    test("scrub position clamps and preserves the exact episode end") {
      assertEquals(0, scrubPosition(-1f, 60_501))
      assertEquals(30_000, scrubPosition(.5f, 60_501))
      assertEquals(60_501, scrubPosition(1f, 60_501))
      assertEquals(60_501, scrubPosition(2f, 60_501))
      assertFailsWith<IllegalArgumentException> { scrubPosition(Float.NaN, 60_501) }
    }

    test("battery identity honors the chosen usb match") {
      assertEquals("chosen", batteryHeadphoneAddress("chosen", "other", "previous"))
      assertEquals("current", batteryHeadphoneAddress(null, "current", "previous"))
      assertEquals("previous", batteryHeadphoneAddress(null, null, "previous"))
      assertNull(batteryHeadphoneAddress(null, null, null))
    }

    test("podcast trim changes boundaries and advances only after marking") {
      val episode =
        Episode(
          "rss",
          "id",
          "Example",
          "https://example.com/audio.mp3",
          600_000,
          revision = "r1",
          audioVersion = "v1",
          podcastId = "feed:example",
        )
      val library = PodcastLibrary(podcastTrims = mapOf("feed:example" to PodcastTrim(30, 20)))
      val config = library.configFor(episode)
      val sections = segment(episode, config)
      assertEquals(30_000L, sections.first().startMs)
      assertEquals(580_000L, sections.last().endMs)
      assertNotEquals(segment(episode, Segmentation()).first().id, sections.first().id)
      assertEquals(0L, advancedPosition(episode, emptyList(), config))
      val section = sections.single()
      val completion =
        Completion(
          section.id,
          episode.revision,
          episode.key,
          episode.audioVersion,
          section.startMs,
          section.endMs,
        )
      assertEquals(600_000L, advancedPosition(episode, listOf(completion), config))
      assertEquals(Segmentation(), library.configFor(episode.copy(podcastId = "other")))
      assertTrue(
        segment(episode.copy(positionMs = 590_000), config.copy(skipListened = true)).isEmpty(),
      )
    }

    test("segmentation preserves exact original timeline") {
      val halves = segment(episode, Segmentation())
      assertEquals(
        listOf(0L to 1_800_000L, 1_800_000L to 3_600_000L),
        halves.map { it.startMs to it.endMs },
      )
      val chunks = segment(episode, Segmentation(chunkMinutes = 5))
      assertEquals(12, chunks.size)
      assertEquals(0L, chunks.first().startMs)
      assertEquals(episode.durationMs, chunks.last().endMs)
      assertTrue(chunks.zipWithNext().all { (a, b) -> a.endMs == b.startMs })
      assertEquals(chunks, segment(episode, Segmentation(chunkMinutes = 5)))
      assertEquals(1, segment(episode, Segmentation(false)).size)
      assertEquals(1, segment(episode.copy(positionMs = 0), Segmentation()).size)
      assertEquals(1, segment(episode.copy(positionMs = episode.durationMs), Segmentation()).size)
      val m4a = segment(episode, Segmentation(chunkFormat = "m4a"))
      assertTrue(m4a.all { it.fileName.endsWith(".m4a") })
      assertEquals(
        halves.map { it.id },
        m4a.map { it.id },
      ) // Completion is independent of encoding.
      assertNotEquals(
        halves.first().id,
        segment(episode.copy(audioVersion = "v2"), Segmentation()).first().id,
      )
    }

    test("skipping listened audio starts at the position and keeps chunk boundaries") {
      val rest = segment(episode, Segmentation(skipListened = true, chunkFormat = "m4a"))
      assertEquals(listOf(1_800_000L to 3_600_000L), rest.map { it.startMs to it.endMs })
      // A single clipped section is re-encoded, so it takes the chunk format, not the source's.
      assertTrue(rest.single().fileName.endsWith(".m4a"))
      assertTrue(
        segment(
            episode.copy(positionMs = 0),
            Segmentation(skipListened = true, chunkFormat = "m4a"),
          )
          .single()
          .fileName
          .endsWith(".mp3"),
      )
      // Same section identity as the second half of a split, so earlier acknowledgements still
      // apply.
      assertEquals(segment(episode, Segmentation()).last().id, rest.single().id)
      val chunks = segment(episode, Segmentation(chunkMinutes = 10, skipListened = true))
      assertEquals(3, chunks.size)
      assertEquals(1_800_000L, chunks.first().startMs)
      assertEquals(1, segment(episode.copy(positionMs = 0), Segmentation(skipListened = true)).size)
      assertEquals(
        0L,
        segment(episode.copy(positionMs = 0), Segmentation(skipListened = true)).single().startMs,
      )
    }

    test("irregular position chunks remain contiguous and short tail is kept") {
      val sections =
        segment(episode.copy(durationMs = 3_601_000, positionMs = 1_821_000), Segmentation(true, 5))
      assertTrue(sections.any { it.endMs == 1_821_000L })
      assertEquals(3_601_000L, sections.last().endMs)
      assertTrue(sections.all { it.endMs > it.startMs && it.endMs - it.startMs <= 300_000L })
      assertFailsWith<IllegalArgumentException> {
        segment(episode, Segmentation(chunkMinutes = -1))
      }
    }

    test("out of order completion does not skip gaps or replay old media") {
      val chunks = segment(episode, Segmentation(chunkMinutes = 5))
      fun completed(index: Int) =
        chunks[index].let {
          Completion(it.id, episode.revision, it.episodeKey, it.audioVersion, it.startMs, it.endMs)
        }
      assertEquals(1_800_000, advancedPosition(episode, listOf(completed(7))))
      assertEquals(
        episode.positionMs,
        advancedPosition(
          episode.copy(revision = "explicit-rewind"),
          listOf(completed(6), completed(7)),
        ),
      )
      assertEquals(
        2_400_000,
        advancedPosition(episode, listOf(completed(7), completed(6), completed(6))),
      )
      assertEquals(
        1_800_000,
        advancedPosition(episode.copy(audioVersion = "changed"), listOf(completed(6))),
      )
      assertEquals(
        2_500_000,
        advancedPosition(episode.copy(positionMs = 2_500_000), listOf(completed(6))),
      )
    }

    test("failed preparation never publishes new manifest or readiness") {
      val platform = FakePlatform()
      val controller = PodcastController(platform)
      controller.importSnapshot(
        podcastJson.encodeToString(PlaylistSnapshot(name = "Wanted", episodes = listOf(episode))),
      )
      platform.failPreparation = true
      controller.run { prepare() }
      assertTrue(controller.state.value.library.manifests.isEmpty())
      assertTrue(controller.state.value.readySectionIds.isEmpty())
      assertTrue(controller.status.value.contains("failed"))
      assertFalse(PocketCastsBackend.capabilities.positionWrites)
    }

    test("round trip restores mapping and rechecks local files") {
      val platform = FakePlatform()
      val controller = PodcastController(platform)
      controller.configure(Segmentation(skipListened = false)) // Two sections: before and after.
      controller.importSnapshot(
        podcastJson.encodeToString(PlaylistSnapshot(name = "Wanted", episodes = listOf(episode))),
      )
      controller.prepare()
      assertTrue(controller.state.value.readyForDevice())
      val partial =
        controller.state.value.copy(
          readySectionIds = setOf(controller.state.value.readySectionIds.first()),
        )
      assertFalse(partial.readyForDevice())
      val section = controller.state.value.library.manifests.single().sections.last()
      controller.markPlayed(section)
      controller.markPlayed(section)
      assertEquals(1, controller.state.value.library.completions.size)
      assertEquals(3_600_000, advancedPosition(episode, controller.state.value.library.completions))
      platform.files.clear()
      val restored = PodcastController(platform)
      restored.load()
      assertTrue(restored.state.value.readySectionIds.isEmpty())
      assertEquals(section, restored.state.value.library.manifests.single().sections.last())
      restored.setTarget("fixture-device")
      assertFailsWith<PodcastProblem> { restored.copyToDevice() }
      assertFalse(platform.exported)
    }

    test("episode position is one correctable point and survives reload") {
      val platform = FakePlatform()
      val controller = PodcastController(platform)
      controller.importSnapshot(
        podcastJson.encodeToString(PlaylistSnapshot(name = "Wanted", episodes = listOf(episode))),
      )
      controller.prepare()
      val section = controller.state.value.library.manifests.single().sections.last()
      controller.markPlayed(section)
      assertEquals(episode.durationMs, episodePosition(episode, controller.state.value.library))
      controller.setEpisodePosition(episode.key, 600_000)
      assertEquals(600_000, episodePosition(episode, controller.state.value.library))
      val restored = PodcastController(platform)
      restored.load()
      assertEquals(600_000, episodePosition(episode, restored.state.value.library))
      assertEquals(
        episode.positionMs,
        episodePosition(episode.copy(revision = "new"), restored.state.value.library),
      )
      assertFailsWith<IllegalArgumentException> {
        restored.setEpisodePosition(episode.key, episode.durationMs + 1)
      }
      Unit
    }

    test("rss durations and malformed snapshots") {
      assertEquals(3_661_500, rssDurationMs("1:01:01.5"))
      assertEquals(90_000, rssDurationMs("90"))
      assertFailsWith<IllegalArgumentException> { rssDurationMs("NaN") }
      assertFailsWith<IllegalArgumentException> { rssDurationMs("") }
      assertFailsWith<IllegalArgumentException> {
        PlaylistSnapshot(name = "A", episodes = listOf(episode, episode)).validate()
      }
      assertFailsWith<IllegalArgumentException> { episode.copy(positionMs = -1).validate() }
      assertFailsWith<IllegalArgumentException> { episode.copy(extension = "../mp3").validate() }
      assertFailsWith<IllegalArgumentException> {
        episode.copy(audioUrl = "http://example.com/audio").validate()
      }
    }

    test("cloud sends only metadata and requires revision match") {
      val platform = FakePlatform()
      val controller = PodcastController(platform)
      platform.feed =
        RssFeed(
          "Wanted",
          listOf(RssItem("episode-1", "An hour", episode.audioUrl, "3600", "10", "audio/mpeg")),
        )
      controller.importRss("https://example.com/feed.xml")
      controller.prepare()
      controller.setTarget("private-local-usb-path")
      controller.configureCloud("https://example.supabase.co", "publishable-test-key")
      controller.signIn("fixture@example.com", "fixture-password")
      controller.pushCloud()
      assertTrue(platform.lastPush.contains("https://example.com/feed.xml"))
      assertFalse(platform.lastPush.contains("private-local-usb-path"))
      assertFalse(platform.lastPush.contains("readySectionIds"))
      assertFalse(platform.lastPush.contains("fixture-password"))
      assertEquals(1L, controller.state.value.cloudRevision)
      assertTrue(controller.signedIn.value)
      platform.rejectPush = true
      controller.run { pushCloud() }
      assertEquals(1L, controller.state.value.cloudRevision)
      assertEquals("private-local-usb-path", controller.state.value.target)
      // RSS has no account position, so the episode is one unsplit section.
      assertEquals(1, controller.state.value.readySectionIds.size)
      controller.signOut()
      assertFalse(controller.signedIn.value)
      assertEquals("private-local-usb-path", controller.state.value.target)
      assertFailsWith<IllegalArgumentException> { controller.pushCloud() }
      Unit
    }

    test("cloud restore merges acknowledgements and rechecks new manifests") {
      val platform = FakePlatform()
      val controller = PodcastController(platform)
      val playlist = PlaylistSnapshot(name = "Wanted", episodes = listOf(episode))
      controller.importSnapshot(podcastJson.encodeToString(playlist))
      controller.prepare()
      controller.markPlayed(controller.state.value.library.manifests.single().sections.last())
      controller.setTarget("local-usb")
      controller.configureCloud("https://example.supabase.co", "publishable-test-key")
      controller.signIn("fixture@example.com", "fixture-password")
      val remoteConfig = Segmentation(chunkMinutes = 5)
      val remoteSections = segment(episode, remoteConfig)
      val remotePlayed =
        remoteSections.first().let {
          Completion(it.id, episode.revision, it.episodeKey, it.audioVersion, it.startMs, it.endMs)
        }
      platform.remoteDocument =
        CloudDocument(
          4,
          PodcastLibrary(
            playlist = playlist,
            config = remoteConfig,
            manifests = listOf(Manifest(episode, remoteConfig, remoteSections)),
            completions = listOf(remotePlayed),
          ),
        )
      controller.pullCloud()
      assertEquals(4L, controller.state.value.cloudRevision)
      assertEquals(remoteConfig, controller.state.value.library.config)
      assertEquals(2, controller.state.value.library.completions.size)
      assertTrue(controller.state.value.readySectionIds.isEmpty())
      assertEquals("local-usb", controller.state.value.target)
      assertFalse(platform.saved!!.contains("fixture-token"))
      assertFalse(platform.saved!!.contains("fixture-password"))
      assertFailsWith<PodcastProblem> {
        controller.configureCloud("https://example.supabase.co", "sb_secret_do-not-use")
      }
      Unit
    }

    test("rss keeps newest usable items and skips broken ones") {
      runBlocking {
        fun item(n: Int, duration: String = "60", url: String = "https://example.com/$n.mp3") =
          RssItem("guid-$n", "Episode $n", url, duration, "100", "audio/mp4")
        val feed =
          RssFeed(
            "Show",
            listOf(
              item(1, duration = ""),
              item(2, url = "http://example.com/2.mp3"),
              item(3, url = ""),
              item(4),
              item(4),
              item(5, duration = "1:02:03"),
              item(6),
              item(7),
            ),
          )
        val imported = rssSnapshot("https://example.com/feed", feed, latest = 3)
        assertEquals(
          listOf("Episode 4", "Episode 5", "Episode 6"),
          imported.snapshot.episodes.map { it.title },
        )
        assertEquals(4, imported.skipped)
        assertEquals(3_723_000L, imported.snapshot.episodes[1].durationMs)
        assertEquals("m4a", imported.snapshot.episodes[0].extension)
        assertFailsWith<PodcastProblem> {
          rssSnapshot("https://example.com/feed", RssFeed("", listOf(item(1, ""))), 3)
        }
        assertFailsWith<IllegalArgumentException> {
          rssSnapshot("https://example.com/feed", feed, 0)
        }

        val platform = FakePlatform().apply { this.feed = feed }
        val controller = PodcastController(platform)
        controller.run { importRss("https://example.com/feed", 2) }
        assertEquals(2, controller.state.value.library.playlist!!.episodes.size)
        assertEquals(2, controller.state.value.library.feedLatest)
        assertTrue(controller.status.value.contains("skipped"), controller.status.value)
      }
    }

    test("device manifest omits urls even when provider ids contain them") {
      val source = episode.copy(id = "https://publisher.example/private-id?access=example-only")
      val config = Segmentation(false)
      val manifest =
        deviceManifest(
          PodcastLibrary(manifests = listOf(Manifest(source, config, segment(source, config)))),
        )
      val encoded = podcastJson.encodeToString(manifest)
      assertFalse(encoded.contains("https://"))
      assertFalse(encoded.contains("access="))
      assertEquals(source.key, manifest.episodes.single().episodeKey)
    }

    test("export folders group episodes by show without exposing source ids") {
      val first =
        episode.copy(podcastId = "https://example.com/feed?secret=1", podcastTitle = "Show / One")
      val second = first.copy(id = "episode-2", title = "Second")
      val other = first.copy(id = "episode-3", podcastId = "other")
      val config = Segmentation(false)
      val episodes = listOf(first, second, other)
      val manifests = episodes.map { Manifest(it, config, segment(it, config)) }
      val device = deviceManifest(PodcastLibrary(manifests = manifests))
      val folders =
        podcastExportFolders(manifests.flatMap { it.sections }, podcastJson.encodeToString(device))
      assertEquals(device.episodes[0].folder, device.episodes[1].folder)
      assertNotEquals(device.episodes[0].folder, device.episodes[2].folder)
      assertTrue(folders.values.all { it.matches(Regex("[A-Za-z0-9_-]{1,50}")) })
      assertFalse(podcastJson.encodeToString(device).contains("secret=1"))
      assertEquals(first.durationMs, device.episodes[0].durationMs)
      assertEquals("Show / One", device.episodes[0].podcastTitle)
    }

    test("saved settings are matched to what the platform can prepare") {
      val stored =
        podcastJson.encodeToString(
          LocalPodcastState(
            library =
              PodcastLibrary(
                config =
                  Segmentation(
                    splitAtPosition = true,
                    chunkMinutes = 15,
                    chunkFormat = "mp3",
                    skipListened = true,
                  ),
                podcastTrims = mapOf("feed:a" to PodcastTrim(30, 0, SplitMode.Chapters)),
              ),
          ),
        )
      // Android encodes only M4A.
      val android = PodcastController(FakePlatform(setOf("m4a")).apply { saved = stored })
      android.load()
      assertEquals("m4a", android.state.value.library.config.chunkFormat)
      assertEquals(15, android.state.value.library.config.chunkMinutes)
      // The browser copies whole episodes only.
      val web = PodcastController(FakePlatform(emptySet()).apply { saved = stored })
      web.load()
      // Whole episodes only, chapters included: it can't cut audio.
      assertEquals(
        Segmentation(false, 0, "mp3", false, split = SplitMode.Whole),
        web.state.value.library.config,
      )
      // A podcast set to split by chapter elsewhere keeps its trim but is copied whole here.
      assertEquals(PodcastTrim(30, 0), web.state.value.library.podcastTrims["feed:a"])
      assertEquals(
        SplitMode.Chapters,
        android.state.value.library.podcastTrims.getValue("feed:a").split,
      )
      web.configure(Segmentation(splitAtPosition = true, split = SplitMode.Chapters))
      assertFalse(web.state.value.library.config.splitAtPosition)
      assertEquals(SplitMode.Whole, web.state.value.library.config.splitMode)
    }

    test("widget distinguishes last copy from next preparation") {
      val config = Segmentation(skipListened = true)
      val manifest = Manifest(episode, config, segment(episode, config))
      val library =
        PodcastLibrary(
          playlist = PlaylistSnapshot(name = "Test", episodes = listOf(episode)),
          config = config,
          manifests = listOf(manifest),
        )
      val state =
        LocalPodcastState(
          library = library,
          readySectionIds = manifest.sections.map { it.id }.toSet(),
          lastCopied = deviceManifest(library),
        )
      assertEquals("Last copy: 1 eps · 30m · 0 marked", podcastWidgetSummary(state).copied)
      assertEquals("Ready: 1 eps · 30m", podcastWidgetSummary(state).available)
      assertEquals("Last copy: unknown", podcastWidgetSummary(state.copy(lastCopied = null)).copied)
      assertEquals(
        "To prepare: 1 eps · 30m",
        podcastWidgetSummary(state.copy(readySectionIds = emptySet())).available,
      )
    }

    test("pocket casts sends only marked contiguous progress and rejects conflicts") {
      val platform = FakePlatform()
      val source =
        episode.copy(backend = "pocket-casts", id = "ep-1", revision = "pocketcasts:1800000")
      val config = Segmentation()
      val manifest = Manifest(source, config, segment(source, config))
      val controller = PodcastController(platform)
      controller.state.value =
        LocalPodcastState(
          library =
            PodcastLibrary(
              playlist = PlaylistSnapshot(name = "Test", episodes = listOf(source)),
              manifests = listOf(manifest),
            ),
          pocketCasts = PocketCastsSession(accessToken = "fixture", expiresAtMs = Long.MAX_VALUE),
        )
      platform.pocketEpisode =
        """{"uuid":"ep-1","podcastUuid":"pod-1","playedUpTo":1800,"playingStatus":2}"""
      assertFailsWith<PodcastProblem> { controller.sendPosition(source.key) }
      assertNull(platform.pocketWrite)
      controller.markPlayed(manifest.sections.last())
      controller.sendPosition(source.key)
      val sent =
        kotlinx.serialization.json.Json.parseToJsonElement(platform.pocketWrite!!).jsonObject
      assertEquals("ep-1", sent["uuid"]?.jsonPrimitive?.content)
      assertEquals("pod-1", sent["podcast"]?.jsonPrimitive?.content)
      assertEquals("3600", sent["position"]?.jsonPrimitive?.content)
      assertEquals("3", sent["status"]?.jsonPrimitive?.content)
      platform.pocketWrite = null
      platform.pocketEpisode =
        """{"uuid":"ep-1","podcastUuid":"pod-1","playedUpTo":2000,"playingStatus":2}"""
      assertFailsWith<PodcastProblem> { controller.sendPosition(source.key) }
      assertNull(platform.pocketWrite)
    }

    test("download reports each episode and persists completed downloads") {
      val platform = FakePlatform()
      val second = episode.copy(id = "episode-2", title = "Second episode")
      val controller = PodcastController(platform)
      controller.state.value =
        LocalPodcastState(
          library =
            PodcastLibrary(
              playlist = PlaylistSnapshot(name = "Test", episodes = listOf(episode, second)),
            ),
        )

      assertTrue(controller.run { downloadOriginals() })
      assertEquals(listOf(episode.key, second.key), platform.originals)
      assertTrue(platform.statuses.any { it.startsWith("Downloading 1 of 2: ${episode.title}") })
      assertTrue(platform.statuses.any { it.startsWith("Downloading 2 of 2: ${second.title}") })
      assertEquals(setOf(episode.key, second.key), controller.state.value.downloadedEpisodeKeys)
    }

    test("sync with nothing left still clears the headphones") {
      val platform = FakePlatform()
      val controller = PodcastController(platform)
      controller.state.value =
        LocalPodcastState(
          library =
            PodcastLibrary(playlist = PlaylistSnapshot(name = "Test", episodes = emptyList())),
          target = "fixture-device",
          lastCopied =
            DeviceManifest(
              episodes = listOf(DeviceEpisode("rss", "gone", "Gone", "v1", emptyList())),
            ),
        )

      assertTrue(controller.run { copyToDevice() }, controller.status.value)
      assertTrue(platform.exported)
      assertTrue(controller.state.value.lastCopied!!.episodes.isEmpty())
      assertTrue(controller.state.value.upToDateOnDevice())
    }

    test("download keeps going past a failure and says which episode failed") {
      val platform = FakePlatform()
      val second = episode.copy(id = "episode-2", title = "Second episode")
      platform.failDownloads += episode.key
      val controller = PodcastController(platform)
      controller.state.value =
        LocalPodcastState(
          library =
            PodcastLibrary(
              playlist = PlaylistSnapshot(name = "Test", episodes = listOf(episode, second)),
            ),
        )

      assertFalse(controller.run { downloadOriginals() })
      assertEquals(listOf(second.key), platform.originals)
      assertEquals(setOf(second.key), controller.state.value.downloadedEpisodeKeys)
      val message = controller.status.value
      assertTrue(message.startsWith("Downloaded 1 of 2."), message)
      assertTrue(message.contains("“${episode.title}”: the server answered HTTP 404"), message)
      assertNull(controller.progress.value)
    }

    test("download carries on into processing so episodes are ready to sync") {
      val platform = FakePlatform()
      val second = episode.copy(id = "episode-2", title = "Second episode")
      val controller = PodcastController(platform)
      controller.state.value =
        LocalPodcastState(
          library =
            PodcastLibrary(
              playlist = PlaylistSnapshot(name = "Test", episodes = listOf(episode, second)),
            ),
          target = "fixture-device",
        )

      assertTrue(controller.run { downloadAndPrepare() }, controller.status.value)
      assertEquals(setOf(episode.key, second.key), controller.state.value.downloadedEpisodeKeys)
      assertTrue(controller.state.value.readyForDevice())
    }

    test("a failed download stops before processing") {
      val platform = FakePlatform()
      val second = episode.copy(id = "episode-2", title = "Second episode")
      platform.failDownloads += episode.key
      val controller = PodcastController(platform)
      controller.state.value =
        LocalPodcastState(
          library =
            PodcastLibrary(
              playlist = PlaylistSnapshot(name = "Test", episodes = listOf(episode, second)),
            ),
        )

      assertFalse(controller.run { downloadAndPrepare() })
      assertTrue(controller.status.value.startsWith("Downloaded 1 of 2."), controller.status.value)
      assertFalse(controller.state.value.readyForDevice())
    }
  }

private class FakePlatform(override val splitFormats: Set<String> = setOf("mp3", "m4a")) :
  PodcastPlatform {
  override val description = "Fixture"
  var saved: String? = null
  var failPreparation = false
  var exported = false
  var rejectPush = false
  var lastPush = ""
  var remoteDocument: CloudDocument? = null
  var feed: RssFeed? = null
  var pocketEpisode: String? = null
  var pocketWrite: String? = null
  val files = mutableSetOf<String>()
  val originals = mutableListOf<String>()
  val statuses = mutableListOf<String>()

  val failDownloads = mutableSetOf<String>()

  override suspend fun downloadOriginal(episode: Episode, onProgress: (Long, Long) -> Unit) {
    if (episode.key in failDownloads) throw PodcastProblem("The server answered HTTP 404")
    onProgress(50, 100)
    onProgress(100, 100)
    originals += episode.key
  }

  override fun publishStatus(status: String, state: LocalPodcastState) {
    statuses += status
  }

  override suspend fun readState() = saved

  override suspend fun saveState(state: String) {
    saved = state
  }

  override suspend fun prepare(episode: Episode, sections: List<Section>) {
    if (failPreparation) error("download interrupted")
    files += sections.map { it.id }
  }

  override suspend fun available(section: Section) = section.id in files

  override suspend fun export(sections: List<Section>, target: String, manifest: String) {
    exported = true
  }

  override suspend fun rss(url: String): RssFeed = requireNotNull(feed)

  override suspend fun request(
    url: String,
    method: String,
    headers: Map<String, String>,
    body: String?,
  ): String =
    when {
      url.endsWith("/user/episode") && pocketEpisode != null -> pocketEpisode!!
      url.endsWith("/sync/update_episode") -> {
        pocketWrite = body
        "{}"
      }
      url.contains("/auth/") -> """{"access_token":"fixture-token","user":{"id":"fixture-user"}}"""
      url.endsWith("cadence_put") -> {
        if (rejectPush) error("conflict")
        lastPush = body!!
        "1"
      }
      else -> remoteDocument?.let { podcastJson.encodeToString(it) } ?: "null"
    }
}

private val episode =
  Episode(
    "fixture",
    "episode-1",
    "An hour",
    "https://example.com/audio.mp3",
    3_600_000,
    1_800_000,
    "rev1",
    "audio-v1",
  )
