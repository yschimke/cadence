package ee.schimke.cadence.podcasts

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.*
import kotlinx.serialization.json.*

val ThirdPartyServicesTest by
  testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    test("audiobookshelf sign in import download and conflict checked position sync") {
      val platform = MockServicePlatform()
      val controller = PodcastController(platform)

      controller.signInAudiobookshelf("https://abs.example/", "alice", "secret")
      assertEquals("https://abs.example", controller.state.value.audiobookshelf.server)
      assertEquals("abs-jwt-1", controller.state.value.audiobookshelf.token)
      assertEquals(
        listOf("Audiobooks", "Podcasts"),
        controller.audiobookshelfLibraries.value.map { it.name },
      )

      // Import "Continue listening" (one book with chapters + progress, one podcast episode).
      controller.importAudiobookshelf(AUDIOBOOKSHELF_IN_PROGRESS, 5)
      val episodes = controller.state.value.library.playlist!!.episodes
      assertEquals(2, episodes.size)
      val book = episodes[0]
      assertEquals(AUDIOBOOKSHELF_BACKEND, book.backend)
      assertEquals("li_book_1", book.id)
      assertEquals("Dune", book.title)
      assertEquals(3_600_000L, book.durationMs)
      assertEquals(300_000L, book.positionMs)
      assertEquals("m4a", book.extension)
      assertEquals(listOf(600_000L, 1_800_000L), book.chapterMs)
      assertEquals("https://abs.example/api/items/li_book_1/file/ino_1/download", book.audioUrl)
      // Persisted library never contains credentials or downloadHeaders.
      assertFalse(platform.storedState!!.contains("abs-jwt-1"))
      assertTrue(book.downloadHeaders.isEmpty())

      val pod = episodes[1]
      assertEquals("li_pod_1/ep_42", pod.id)
      assertEquals("Pilot Episode", pod.title)
      assertEquals(1_200_000L, pod.durationMs)
      assertEquals(60_000L, pod.positionMs)

      // Download attaches Authorization: Bearer header transiently.
      assertTrue(controller.run { downloadOriginals() })
      assertEquals(
        "Bearer abs-jwt-1",
        platform.downloadedHeaders["https://abs.example/api/items/li_book_1/file/ino_1/download"]
          ?.get("Authorization"),
      )

      // Prepare + advance position + send position back to Audiobookshelf via PATCH.
      assertTrue(controller.run { prepare() })
      controller.setEpisodePosition(book.key, 900_000L)
      assertTrue(controller.run { sendPosition(book.key) })
      assertEquals("PATCH", platform.lastPatchMethod)
      assertEquals("https://abs.example/api/me/progress/li_book_1", platform.lastPatchUrl)
      val patchJson = Json.parseToJsonElement(platform.lastPatchBody!!).jsonObject
      assertEquals(900.0, patchJson["currentTime"]!!.jsonPrimitive.double)

      // If another client moved the remote position, conflict check refuses overwrite.
      platform.absRemoteProgressSec = 1500.0
      controller.setEpisodePosition(book.key, 1_200_000L)
      assertFalse(controller.run { sendPosition(book.key) })
      assertTrue(controller.status.value.contains("moved in Audiobookshelf"))

      // API token sign-in works too.
      controller.signOutAudiobookshelf()
      assertFalse(controller.state.value.audiobookshelf.signedIn)
      controller.signInAudiobookshelfToken("https://abs.example", "abs-jwt-1")
      assertTrue(controller.state.value.audiobookshelf.signedIn)
    }

    test("subsonic auth import and authenticated downloads") {
      val platform = MockServicePlatform()
      val controller = PodcastController(platform)

      // Standard salted-MD5 auth query check.
      val query =
        subsonicAuthQuery(
          SubsonicSession("https://music.example", username = "bob", password = "pw"),
          json = true,
          salt = "abc123",
        )
      assertTrue(query.contains("u=bob&t="))
      assertTrue(query.contains("&s=abc123&v=1.16.1&c=Cadence&f=json"))

      // OpenSubsonic API key auth query check.
      val apiKeyQuery =
        subsonicAuthQuery(SubsonicSession("https://music.example", apiKey = "key-99"), json = false)
      assertEquals("apiKey=key-99&v=1.16.1&c=Cadence", apiKeyQuery)

      // Sign in and browse playlists + newest albums.
      controller.signInSubsonic("https://music.example/", "bob", "pw")
      assertEquals(listOf("Swim Mix"), controller.subsonicPlaylists.value.map { it.name })
      assertEquals(listOf("Ambient Waves"), controller.subsonicAlbums.value.map { it.name })

      controller.importSubsonic("${SUBSONIC_PLAYLIST_PREFIX}pl1", 10)
      val tracks = controller.state.value.library.playlist!!.episodes
      assertEquals(2, tracks.size)
      assertEquals("mp3", tracks[0].extension)
      assertEquals("flac", tracks[1].extension)
      // Stored URL is credential-free.
      assertEquals("https://music.example/rest/download?id=s1", tracks[0].audioUrl)
      assertFalse(tracks[0].audioUrl.contains("t="))

      // Download appends auth query params only at download time.
      assertTrue(controller.run { downloadOriginals() })
      val dl = platform.downloads.first()
      assertTrue(dl.startsWith("https://music.example/rest/download?id=s1&u=bob&t="))
    }

    test("jellyfin sign in import and download headers") {
      val platform = MockServicePlatform()
      val controller = PodcastController(platform)

      controller.signInJellyfin("https://jf.example/", "carol", "secret")
      assertEquals("jf-tok-1", controller.state.value.jellyfin.accessToken)
      assertEquals("user-1", controller.state.value.jellyfin.userId)
      assertEquals(listOf("Running"), controller.jellyfinPlaylists.value.map { it.name })
      assertEquals(listOf("Night Drive"), controller.jellyfinAlbums.value.map { it.name })

      controller.importJellyfin(JELLYFIN_AUDIOBOOKS, 5)
      val ep = controller.state.value.library.playlist!!.episodes.single()
      assertEquals(JELLYFIN_BACKEND, ep.backend)
      assertEquals("The Hobbit", ep.title)
      assertEquals(3_600_000L, ep.durationMs)
      assertEquals(120_000L, ep.positionMs)
      assertEquals("m4a", ep.extension)
      assertEquals("https://jf.example/Items/jf_book_1/Download", ep.audioUrl)

      assertTrue(controller.run { downloadOriginals() })
      val auth =
        platform.downloadedHeaders["https://jf.example/Items/jf_book_1/Download"]?.get(
          "Authorization",
        )
      assertNotNull(auth)
      assertTrue(auth.contains("""Token="jf-tok-1""""))
    }

    test("libri vox search and https rss normalization") {
      val platform = MockServicePlatform()
      val controller = PodcastController(platform)
      controller.searchLibriVoxBooks("Pride")
      val books = controller.libriVoxResults.value
      assertEquals(1, books.size)
      assertEquals("Pride and Prejudice", books.single().title)
      assertEquals("Jane Austen", books.single().authors)
      assertEquals("https://librivox.org/rss/52", books.single().rssUrl)
    }

    test("plex pin sign in import download and conflict checked position sync") {
      val platform = MockServicePlatform()
      val controller = PodcastController(platform)

      // Plex.tv PIN sign-in discovers the HTTPS server and connects automatically when there is
      // one.
      controller.startPlexPin()
      assertEquals(77L, controller.plexPin.value?.id)
      assertTrue(controller.plexPin.value!!.authUrl.contains("code=ABCD"))
      controller.pollPlexPin()
      assertEquals("https://plex.example:32400", controller.state.value.plex.server)
      assertEquals("plex-tok-1", controller.state.value.plex.token)
      assertEquals("Home Plex", controller.state.value.plex.serverName)
      assertEquals(listOf("Swim Beats"), controller.plexPlaylists.value.map { it.title })
      assertEquals(listOf("Audiobooks"), controller.plexSections.value.map { it.title })

      controller.importPlex("${PLEX_PLAYLIST_PREFIX}901", 5)
      val ep = controller.state.value.library.playlist!!.episodes.single()
      assertEquals(PLEX_BACKEND, ep.backend)
      assertEquals("501", ep.id)
      assertEquals("Chapter One", ep.title)
      assertEquals(1_800_000L, ep.durationMs)
      assertEquals(120_000L, ep.positionMs)
      assertEquals("m4a", ep.extension)
      assertEquals(
        "https://plex.example:32400/library/parts/99/1700/book.m4b?download=1",
        ep.audioUrl,
      )
      // Persisted library never contains X-Plex-Token.
      assertFalse(platform.storedState!!.contains("plex-tok-1"))

      // Download attaches X-Plex-Token transiently in headers.
      assertTrue(controller.run { downloadOriginals() })
      assertEquals(
        "plex-tok-1",
        platform.downloadedHeaders[ep.audioUrl]?.get("X-Plex-Token"),
      )

      // Prepare + advance position + send position back to Plex with conflict check.
      assertTrue(controller.run { prepare() })
      controller.setEpisodePosition(ep.key, 600_000L)
      assertTrue(controller.run { sendPosition(ep.key) })
      assertTrue(platform.lastPlexProgressUrl!!.contains("/:/progress?key=501"))
      assertTrue(platform.lastPlexProgressUrl!!.contains("time=600000"))

      // If another client moved viewOffset in Plex, conflict check refuses overwrite.
      platform.plexRemoteOffsetMs = 900_000L
      controller.setEpisodePosition(ep.key, 750_000L)
      assertFalse(controller.run { sendPosition(ep.key) })
      assertTrue(controller.status.value.contains("moved in Plex"))
    }

    test("secrets split and merge all new service sessions") {
      val state =
        LocalPodcastState(
          audiobookshelf = AudiobookshelfSession("https://abs.example", "tok1", "alice"),
          subsonic = SubsonicSession("https://music.example", "bob", "pw"),
          jellyfin = JellyfinSession("https://jf.example", "jf1", "u1", "carol"),
          plex = PlexSession("https://plex.example:32400", "px1", "Home Plex"),
        )
      val split = PodcastSecrets.split(podcastJson.encodeToString(state))
      assertTrue(split.changed)
      assertNotNull(split.secrets)
      assertFalse(split.library.contains("tok1"))
      assertFalse(split.library.contains("\"pw\""))
      assertFalse(split.library.contains("jf1"))
      assertFalse(split.library.contains("px1"))
      val restored =
        podcastJson.decodeFromString<LocalPodcastState>(
          PodcastSecrets.merge(split.library, split.secrets),
        )
      assertEquals(state, restored)
    }

    test("audiobookshelf and subsonic can be paired together") {
      val platform = MockServicePlatform()
      val controller = PodcastController(platform)
      controller.signInAudiobookshelf("https://abs.example", "alice", "secret")
      controller.signInSubsonic("https://music.example", "bob", "pw")
      controller.importAudiobookshelf(AUDIOBOOKSHELF_IN_PROGRESS, 1)
      controller.importSecond(PodcastSourceKind.Subsonic, "${SUBSONIC_PLAYLIST_PREFIX}pl1", 2)

      val library = controller.state.value.library
      assertEquals(PodcastSourceKind.Audiobookshelf, library.source)
      assertEquals(PodcastSourceKind.Subsonic, library.second?.kind)
      val playlist = library.playlist!!
      assertEquals(3, playlist.episodes.size)
      assertEquals(
        listOf(AUDIOBOOKSHELF_BACKEND, SUBSONIC_BACKEND, SUBSONIC_BACKEND),
        playlist.episodes.map { it.backend },
      )
    }

    test("refuses credentials for mismatched download origin") {
      val platform = MockServicePlatform()
      val controller = PodcastController(platform)
      controller.signInAudiobookshelf("https://abs.example", "alice", "secret")

      // Origin matcher rejects prefix spoofs, different ports, and userinfo.
      assertTrue(
        sameHttpsOrigin(
          "https://ABS.EXAMPLE:443/api/items/1/file/2/download",
          "https://abs.example",
        ),
      )
      assertFalse(sameHttpsOrigin("https://abs.example.evil.com/file.m4b", "https://abs.example"))
      assertFalse(sameHttpsOrigin("https://abs.example:8443/file.m4b", "https://abs.example"))
      assertFalse(sameHttpsOrigin("https://abs.example@evil.com/file.m4b", "https://abs.example"))

      // Crafted snapshot claiming audiobookshelf backend with an attacker URL must never get the
      // token.
      val crafted =
        PlaylistSnapshot(
          name = "Crafted",
          episodes =
            listOf(
              Episode(
                backend = AUDIOBOOKSHELF_BACKEND,
                id = "li_evil",
                title = "Evil",
                audioUrl = "https://attacker.example/steal.m4b",
                durationMs = 60_000,
                revision = "abs:0:0",
                audioVersion = "v1",
                extension = "m4a",
              ),
            ),
        )
      controller.importSnapshot(podcastJson.encodeToString(crafted))
      assertFalse(controller.run { downloadOriginals() })
      assertTrue(platform.downloads.isEmpty())
      assertTrue(platform.downloadedHeaders.isEmpty())
    }

    test("refuses progress send for mismatched server origin") {
      val platform = MockServicePlatform()
      val controller = PodcastController(platform)
      controller.signInAudiobookshelf("https://abs.example", "alice", "secret")
      controller.startPlexPin()
      controller.pollPlexPin()

      val mismatched =
        PlaylistSnapshot(
          name = "Stale servers",
          episodes =
            listOf(
              Episode(
                backend = AUDIOBOOKSHELF_BACKEND,
                id = "li_book",
                title = "Old ABS Book",
                audioUrl = "https://old-abs.example/api/items/li_book/file/1/download",
                durationMs = 600_000,
                revision = "abs:0:0",
                audioVersion = "v1",
                extension = "m4a",
              ),
              Episode(
                backend = PLEX_BACKEND,
                id = "42",
                title = "Old Plex Track",
                audioUrl = "https://old-plex.example/library/parts/42/file.mp3?download=1",
                durationMs = 600_000,
                revision = "plex:0",
                audioVersion = "v1",
                extension = "mp3",
              ),
            ),
        )
      controller.importSnapshot(podcastJson.encodeToString(mismatched))
      val absEp = controller.state.value.library.playlist!!.episodes[0]
      val plexEp = controller.state.value.library.playlist!!.episodes[1]
      platform.downloadedKeys += listOf(absEp.key, plexEp.key)
      assertTrue(controller.run { prepare() })
      controller.setEpisodePosition(absEp.key, 120_000)
      controller.setEpisodePosition(plexEp.key, 120_000)

      assertFalse(controller.run { sendPosition(absEp.key) })
      assertTrue(controller.status.value.contains("doesn't match your signed-in Audiobookshelf"))
      assertFalse(controller.run { sendPosition(plexEp.key) })
      assertTrue(controller.status.value.contains("doesn't match your signed-in Plex"))
      assertEquals(null, platform.lastPatchUrl)
      assertEquals(null, platform.lastPlexProgressUrl)
    }

    test("self hosted audio version namespaces by server origin") {
      val absItem =
        AudiobookshelfItem(
          id = "li_1",
          mediaType = "book",
          title = "Book",
          subtitle = "",
          summary = "",
          published = "",
          durationSeconds = 600.0,
          audioFiles =
            listOf(
              AudiobookshelfAudioFile(
                ino = "1",
                index = 1,
                durationSeconds = 600.0,
                ext = ".m4b",
                mimeType = "audio/mp4",
              ),
            ),
          chaptersMs = emptyList(),
        )
      val absA = audiobookshelfToEpisode("https://abs-a.example", absItem, progress = null)!!
      val absAUpper =
        audiobookshelfToEpisode("https://ABS-A.EXAMPLE:443/", absItem, progress = null)!!
      val absB = audiobookshelfToEpisode("https://abs-b.example", absItem, progress = null)!!
      assertEquals(absA.audioVersion, absAUpper.audioVersion)
      assertTrue(absA.audioVersion != absB.audioVersion)

      val song =
        SubsonicSong(
          id = "10",
          title = "Track",
          artist = "Artist",
          album = "Album",
          albumId = "alb1",
          durationSeconds = 300,
          suffix = "mp3",
          contentType = "audio/mpeg",
          size = 1024,
        )
      val subA = subsonicToEpisode("https://sub-a.example", song)!!
      val subB = subsonicToEpisode("https://sub-b.example", song)!!
      assertTrue(subA.audioVersion != subB.audioVersion)

      val jfItem =
        JellyfinItem(
          id = "jf_1",
          name = "Chapter",
          type = "Audio",
          album = "Album",
          albumId = "alb1",
          artist = "Artist",
          overview = "",
          year = "",
          runTimeTicks = 300 * 10_000_000L,
          playbackPositionTicks = 0L,
          container = "m4b",
          size = 1024,
        )
      val jfA = jellyfinToEpisode("https://jf-a.example", jfItem)!!
      val jfB = jellyfinToEpisode("https://jf-b.example", jfItem)!!
      assertTrue(jfA.audioVersion != jfB.audioVersion)

      val track =
        PlexTrack(
          ratingKey = "42",
          title = "Track",
          artist = "Artist",
          album = "Album",
          parentKey = "/library/metadata/10",
          summary = "",
          year = "",
          durationMs = 300_000,
          viewOffsetMs = 0L,
          partKey = "/library/parts/42/file.mp3",
          container = "mp3",
          size = 1024,
        )
      val plexA = plexToEpisode("https://plex-a.example", track)!!
      val plexB = plexToEpisode("https://plex-b.example", track)!!
      assertTrue(plexA.audioVersion != plexB.audioVersion)
    }

    test("migrates legacy subsonic progress and completions on same server refresh") {
      val platform = MockServicePlatform()
      val s1LegacyVersion = digest("$SUBSONIC_BACKEND|s1|5000000|mp3|210000")
      val s2LegacyVersion = digest("$SUBSONIC_BACKEND|s2|25000000|flac|240000")
      val legacyS1 =
        Episode(
          backend = SUBSONIC_BACKEND,
          id = "s1",
          title = "Lap One",
          audioUrl = "https://MUSIC.EXAMPLE:443/rest/download?id=s1",
          durationMs = 210_000,
          positionMs = 45_000,
          revision = "subsonic:0",
          audioVersion = s1LegacyVersion,
          extension = "mp3",
        )
      val legacyS2 =
        Episode(
          backend = SUBSONIC_BACKEND,
          id = "s2",
          title = "Deep End",
          audioUrl = "https://music.example/rest/download?id=s2",
          durationMs = 240_000,
          positionMs = 0,
          revision = "subsonic:0",
          audioVersion = s2LegacyVersion,
          extension = "flac",
        )
      val legacyFirstCompletion =
        Completion(
          sectionId = digest("${legacyS2.key}|$s2LegacyVersion|0|60000"),
          observedRevision = "subsonic:0",
          episodeKey = legacyS2.key,
          audioVersion = s2LegacyVersion,
          startMs = 0,
          endMs = 60_000,
        )
      val legacyLaterCompletion =
        Completion(
          sectionId = digest("${legacyS2.key}|$s2LegacyVersion|120000|180000"),
          observedRevision = "subsonic:0",
          episodeKey = legacyS2.key,
          audioVersion = s2LegacyVersion,
          startMs = 120_000,
          endMs = 180_000,
        )
      val initialState =
        LocalPodcastState(
          library =
            PodcastLibrary(
              playlist = PlaylistSnapshot(name = "Swim Mix", episodes = listOf(legacyS1, legacyS2)),
              source = PodcastSourceKind.Subsonic,
              sourceList = "${SUBSONIC_PLAYLIST_PREFIX}pl1",
              episodeProgress =
                mapOf(
                  legacyS1.key to EpisodeProgress(s1LegacyVersion, "subsonic:0", 90_000, 1_000L),
                ),
              completions = listOf(legacyFirstCompletion, legacyLaterCompletion),
            ),
        )
      platform.storedState = podcastJson.encodeToString(initialState)

      val controller = PodcastController(platform)
      controller.load()
      controller.signInSubsonic("https://music.example", "bob", "pw")
      controller.importSubsonic("${SUBSONIC_PLAYLIST_PREFIX}pl1", 10)

      val library = controller.state.value.library
      library.validate()
      val refreshedS1 = library.playlist!!.episodes.first { it.id == "s1" }
      val refreshedS2 = library.playlist.episodes.first { it.id == "s2" }

      assertNotEquals(s1LegacyVersion, refreshedS1.audioVersion)
      assertEquals(90_000L, refreshedS1.positionMs)
      assertEquals(refreshedS1.audioVersion, library.episodeProgress[refreshedS1.key]?.audioVersion)
      assertEquals(90_000L, episodePosition(refreshedS1, library))

      assertNotEquals(s2LegacyVersion, refreshedS2.audioVersion)
      assertEquals(60_000L, refreshedS2.positionMs)
      assertEquals(60_000L, episodePosition(refreshedS2, library))
      assertTrue(
        library.completions
          .filter { it.episodeKey == refreshedS2.key }
          .all {
            it.audioVersion == refreshedS2.audioVersion
          },
      )
      // Migrated out-of-order completion still advances once the bridging middle section is played.
      val bridge =
        Completion(
          sectionId = digest("${refreshedS2.key}|${refreshedS2.audioVersion}|60000|120000"),
          observedRevision = "subsonic:0",
          episodeKey = refreshedS2.key,
          audioVersion = refreshedS2.audioVersion,
          startMs = 60_000,
          endMs = 120_000,
        )
      assertEquals(180_000L, advancedPosition(refreshedS2, library.completions + bridge))
    }

    test("does not migrate legacy subsonic progress across different servers") {
      val platform = MockServicePlatform()
      val s1LegacyVersion = digest("$SUBSONIC_BACKEND|s1|5000000|mp3|210000")
      val legacyOtherServerS1 =
        Episode(
          backend = SUBSONIC_BACKEND,
          id = "s1",
          title = "Lap One",
          audioUrl = "https://other-music.example/rest/download?id=s1",
          durationMs = 210_000,
          positionMs = 45_000,
          revision = "subsonic:0",
          audioVersion = s1LegacyVersion,
          extension = "mp3",
        )
      val legacyCompletion =
        Completion(
          sectionId = digest("${legacyOtherServerS1.key}|$s1LegacyVersion|0|60000"),
          observedRevision = "subsonic:0",
          episodeKey = legacyOtherServerS1.key,
          audioVersion = s1LegacyVersion,
          startMs = 0,
          endMs = 60_000,
        )
      val initialState =
        LocalPodcastState(
          library =
            PodcastLibrary(
              playlist = PlaylistSnapshot(name = "Old Mix", episodes = listOf(legacyOtherServerS1)),
              source = PodcastSourceKind.Subsonic,
              sourceList = "${SUBSONIC_PLAYLIST_PREFIX}pl1",
              episodeProgress =
                mapOf(
                  legacyOtherServerS1.key to
                    EpisodeProgress(s1LegacyVersion, "subsonic:0", 90_000, 1_000L),
                ),
              completions = listOf(legacyCompletion),
            ),
        )
      platform.storedState = podcastJson.encodeToString(initialState)

      val controller = PodcastController(platform)
      controller.load()
      controller.signInSubsonic("https://music.example", "bob", "pw")
      controller.importSubsonic("${SUBSONIC_PLAYLIST_PREFIX}pl1", 10)

      val firstLibrary = controller.state.value.library
      val firstS1 = firstLibrary.playlist!!.episodes.first { it.id == "s1" }
      assertEquals(0L, firstS1.positionMs)
      assertEquals(0L, episodePosition(firstS1, firstLibrary))
      assertEquals(s1LegacyVersion, firstLibrary.episodeProgress[firstS1.key]?.audioVersion)
      assertEquals(s1LegacyVersion, firstLibrary.completions.single().audioVersion)

      // A second refresh on the new server must still keep the old server's legacy progress
      // isolated.
      controller.importSubsonic("${SUBSONIC_PLAYLIST_PREFIX}pl1", 10)
      val secondLibrary = controller.state.value.library
      val secondS1 = secondLibrary.playlist!!.episodes.first { it.id == "s1" }
      assertEquals(0L, secondS1.positionMs)
      assertEquals(0L, episodePosition(secondS1, secondLibrary))
      assertEquals(s1LegacyVersion, secondLibrary.episodeProgress[secondS1.key]?.audioVersion)
    }

    test("migrates legacy self hosted progress on same server and second source refresh") {
      val platform = MockServicePlatform()
      val absLegacyVersion = digest("$AUDIOBOOKSHELF_BACKEND|li_book_1|ino_1|3600000")
      val subLegacyVersion = digest("$SUBSONIC_BACKEND|s1|5000000|mp3|210000")
      val legacyBook =
        Episode(
          backend = AUDIOBOOKSHELF_BACKEND,
          id = "li_book_1",
          title = "Dune",
          audioUrl = "https://abs.example/api/items/li_book_1/file/ino_1/download",
          durationMs = 3_600_000,
          positionMs = 300_000,
          revision = "abs:1700000000000:300",
          audioVersion = absLegacyVersion,
          extension = "m4a",
        )
      val legacySub =
        Episode(
          backend = SUBSONIC_BACKEND,
          id = "s1",
          title = "Lap One",
          audioUrl = "https://music.example/rest/download?id=s1",
          durationMs = 210_000,
          positionMs = 50_000,
          revision = "subsonic:0",
          audioVersion = subLegacyVersion,
          extension = "mp3",
        )
      val initialState =
        LocalPodcastState(
          library =
            PodcastLibrary(
              playlist =
                PlaylistSnapshot(name = "Paired", episodes = listOf(legacyBook, legacySub)),
              source = PodcastSourceKind.Audiobookshelf,
              sourceList = AUDIOBOOKSHELF_IN_PROGRESS,
              second =
                SecondSource(
                  kind = PodcastSourceKind.Subsonic,
                  list = "${SUBSONIC_PLAYLIST_PREFIX}pl1",
                  name = "Swim Mix",
                  latest = 2,
                ),
              episodeProgress =
                mapOf(
                  legacyBook.key to
                    EpisodeProgress(absLegacyVersion, "abs:1700000000000:300", 900_000, 1_000L),
                  legacySub.key to EpisodeProgress(subLegacyVersion, "subsonic:0", 120_000, 1_000L),
                ),
            ),
        )
      platform.storedState = podcastJson.encodeToString(initialState)

      val controller = PodcastController(platform)
      controller.load()
      controller.signInAudiobookshelf("https://abs.example", "alice", "secret")
      controller.signInSubsonic("https://music.example", "bob", "pw")
      controller.refreshSource()

      val library = controller.state.value.library
      val refreshedBook = library.playlist!!.episodes.first { it.id == "li_book_1" }
      val refreshedSub = library.playlist.episodes.first { it.id == "s1" }

      assertNotEquals(absLegacyVersion, refreshedBook.audioVersion)
      assertEquals(900_000L, episodePosition(refreshedBook, library))
      assertTrue(controller.run { prepare() })
      assertTrue(controller.run { sendPosition(refreshedBook.key) })
      val patchJson = Json.parseToJsonElement(platform.lastPatchBody!!).jsonObject
      assertEquals(900.0, patchJson["currentTime"]!!.jsonPrimitive.double)

      assertNotEquals(subLegacyVersion, refreshedSub.audioVersion)
      assertEquals(120_000L, refreshedSub.positionMs)
      assertEquals(120_000L, episodePosition(refreshedSub, library))

      // Jellyfin and Plex also migrate same-server legacy progress on refresh.
      val jfLegacyVersion = digest("$JELLYFIN_BACKEND|jf_book_1|90000000|m4a|3600000")
      val legacyJf =
        Episode(
          backend = JELLYFIN_BACKEND,
          id = "jf_book_1",
          title = "The Hobbit",
          audioUrl = "https://jf.example/Items/jf_book_1/Download",
          durationMs = 3_600_000,
          positionMs = 120_000,
          revision = "jellyfin:120",
          audioVersion = jfLegacyVersion,
          extension = "m4a",
        )
      platform.storedState =
        podcastJson.encodeToString(
          LocalPodcastState(
            library =
              PodcastLibrary(
                playlist = PlaylistSnapshot(name = "Audiobooks", episodes = listOf(legacyJf)),
                source = PodcastSourceKind.Jellyfin,
                sourceList = JELLYFIN_AUDIOBOOKS,
                episodeProgress =
                  mapOf(
                    legacyJf.key to
                      EpisodeProgress(jfLegacyVersion, "jellyfin:120", 480_000, 1_000L),
                  ),
              ),
          ),
        )
      val jfController = PodcastController(platform)
      jfController.load()
      jfController.signInJellyfin("https://jf.example", "carol", "secret")
      jfController.importJellyfin(JELLYFIN_AUDIOBOOKS, 5)
      val refreshedJf = jfController.state.value.library.playlist!!.episodes.single()
      assertNotEquals(jfLegacyVersion, refreshedJf.audioVersion)
      assertEquals(480_000L, episodePosition(refreshedJf, jfController.state.value.library))

      val plexLegacyVersion = digest("$PLEX_BACKEND|501|45000000|m4a|1800000")
      val legacyPlex =
        Episode(
          backend = PLEX_BACKEND,
          id = "501",
          title = "Chapter One",
          audioUrl = "https://plex.example:32400/library/parts/99/1700/book.m4b?download=1",
          durationMs = 1_800_000,
          positionMs = 120_000,
          revision = "plex:120",
          audioVersion = plexLegacyVersion,
          extension = "m4a",
        )
      platform.storedState =
        podcastJson.encodeToString(
          LocalPodcastState(
            library =
              PodcastLibrary(
                playlist = PlaylistSnapshot(name = "Swim Beats", episodes = listOf(legacyPlex)),
                source = PodcastSourceKind.Plex,
                sourceList = "${PLEX_PLAYLIST_PREFIX}901",
                episodeProgress =
                  mapOf(
                    legacyPlex.key to
                      EpisodeProgress(plexLegacyVersion, "plex:120", 600_000, 1_000L),
                  ),
              ),
          ),
        )
      val plexController = PodcastController(platform)
      plexController.load()
      plexController.startPlexPin()
      plexController.pollPlexPin()
      plexController.importPlex("${PLEX_PLAYLIST_PREFIX}901", 5)
      val refreshedPlex = plexController.state.value.library.playlist!!.episodes.single()
      assertNotEquals(plexLegacyVersion, refreshedPlex.audioVersion)
      assertEquals(600_000L, episodePosition(refreshedPlex, plexController.state.value.library))
      assertTrue(plexController.run { prepare() })
      assertTrue(plexController.run { sendPosition(refreshedPlex.key) })
      assertTrue(platform.lastPlexProgressUrl!!.contains("time=600000"))
    }
  }

private class MockServicePlatform : PodcastPlatform {
  override val splitFormats = setOf("mp3", "m4a")
  override val description = "test"
  override val supportsOriginalDownloads = true

  var storedState: String? = null
  val downloads = mutableListOf<String>()
  val downloadedHeaders = mutableMapOf<String, Map<String, String>>()
  val downloadedKeys = mutableSetOf<String>()
  val readySections = mutableSetOf<String>()
  var absRemoteProgressSec = 300.0
  var plexRemoteOffsetMs = 120_000L
  var lastPatchMethod: String? = null
  var lastPatchUrl: String? = null
  var lastPatchBody: String? = null
  var lastPlexProgressUrl: String? = null

  override suspend fun readState(): String? = storedState

  override suspend fun saveState(state: String) {
    storedState = PodcastSecrets.split(state).library
  }

  override suspend fun request(
    url: String,
    method: String,
    headers: Map<String, String>,
    body: String?,
  ): String {
    if (method == "PATCH") {
      lastPatchMethod = method
      lastPatchUrl = url
      lastPatchBody = body
      return "{}"
    }
    if (url.contains("/:/progress?")) {
      lastPlexProgressUrl = url
      return "{}"
    }
    return when {
      // Audiobookshelf
      url == "https://abs.example/login" ->
        """{"user":{"id":"u1","username":"alice","token":"abs-jwt-1"}}"""
      url == "https://abs.example/api/me" ->
        """{"username":"alice","mediaProgress":[
            {"libraryItemId":"li_book_1","episodeId":"","currentTime":$absRemoteProgressSec,"duration":3600,"isFinished":false,"lastUpdate":1700000000000},
            {"libraryItemId":"li_pod_1","episodeId":"ep_42","currentTime":60,"duration":1200,"isFinished":false,"lastUpdate":1700000000000}
          ]}"""
      url == "https://abs.example/api/libraries" ->
        """{"libraries":[{"id":"lib1","name":"Audiobooks","mediaType":"book"},{"id":"lib2","name":"Podcasts","mediaType":"podcast"}]}"""
      url == "https://abs.example/api/me/items-in-progress" ->
        """{"libraryItems":[{"id":"li_book_1"},{"id":"li_pod_1","recentEpisode":{"id":"ep_42"}}]}"""
      url == "https://abs.example/api/items/li_book_1?expanded=1" ->
        """{"id":"li_book_1","mediaType":"book","media":{"duration":3600,"metadata":{"title":"Dune","authorName":"Frank Herbert","narratorName":"Scott Brick","description":"Arrakis","publishedYear":"1965"},"chapters":[{"start":0},{"start":600},{"start":1800}],"audioFiles":[{"ino":"ino_1","index":1,"duration":3600,"mimeType":"audio/mp4","metadata":{"ext":".m4b"}}]}}"""
      url == "https://abs.example/api/items/li_pod_1?expanded=1" ->
        """{"id":"li_pod_1","mediaType":"podcast","media":{"metadata":{"title":"Tech Show"},"episodes":[{"id":"ep_42","title":"Pilot Episode","description":"First","pubDate":"2026-01-01","duration":1200,"audioFile":{"ino":"ino_ep","index":1,"duration":1200,"mimeType":"audio/mpeg","metadata":{"ext":".mp3"}}}]}}"""
      url == "https://abs.example/api/me/progress/li_book_1" ->
        """{"libraryItemId":"li_book_1","currentTime":$absRemoteProgressSec,"duration":3600,"isFinished":false,"lastUpdate":1700000000000}"""

      // Subsonic / OpenSubsonic
      url.startsWith("https://music.example/rest/ping?") ->
        """{"subsonic-response":{"status":"ok","version":"1.16.1"}}"""
      url.startsWith("https://music.example/rest/getPlaylists?") ->
        """{"subsonic-response":{"status":"ok","playlists":{"playlist":[{"id":"pl1","name":"Swim Mix","songCount":2}]}}}"""
      url.startsWith("https://music.example/rest/getAlbumList2?") ->
        """{"subsonic-response":{"status":"ok","albumList2":{"album":[{"id":"al1","name":"Ambient Waves","artist":"Oceanic","songCount":8}]}}}"""
      url.startsWith("https://music.example/rest/getPlaylist?id=pl1") ->
        """{"subsonic-response":{"status":"ok","playlist":{"id":"pl1","name":"Swim Mix","entry":[
            {"id":"s1","title":"Lap One","artist":"Poolside","album":"Summer","albumId":"al2","duration":210,"size":5000000,"suffix":"mp3","contentType":"audio/mpeg"},
            {"id":"s2","title":"Deep End","artist":"Poolside","album":"Summer","albumId":"al2","duration":240,"size":25000000,"suffix":"flac","contentType":"audio/flac"}
          ]}}}"""

      // Jellyfin
      url == "https://jf.example/Users/AuthenticateByName" ->
        """{"AccessToken":"jf-tok-1","User":{"Id":"user-1","Name":"carol"}}"""
      url.contains("IncludeItemTypes=Playlist") -> """{"Items":[{"Id":"jpl1","Name":"Running"}]}"""
      url.contains("IncludeItemTypes=MusicAlbum") ->
        """{"Items":[{"Id":"jal1","Name":"Night Drive","AlbumArtist":"Synth"}]}"""
      url.contains("IncludeItemTypes=AudioBook") ->
        """{"Items":[{"Id":"jf_book_1","Name":"The Hobbit","Type":"AudioBook","AlbumArtist":"J.R.R. Tolkien","RunTimeTicks":36000000000,"MediaSources":[{"Container":"m4b","Size":90000000}],"UserData":{"PlaybackPositionTicks":1200000000}}]}"""

      // Plex
      url == "https://plex.tv/api/v2/pins?strong=true" -> """{"id":77,"code":"ABCD"}"""
      url == "https://plex.tv/api/v2/pins/77" ->
        """{"id":77,"code":"ABCD","authToken":"plex-account-tok"}"""
      url == "https://plex.tv/api/v2/resources?includeHttps=1" ->
        """[{"name":"Home Plex","provides":"server","accessToken":"plex-tok-1","connections":[{"uri":"https://plex.example:32400","relay":false}]}]"""
      url == "https://plex.example:32400/library/sections" ->
        """{"MediaContainer":{"Directory":[{"key":"3","title":"Audiobooks","type":"artist"},{"key":"1","title":"Movies","type":"movie"}]}}"""
      url == "https://plex.example:32400/playlists?playlistType=audio" ->
        """{"MediaContainer":{"Metadata":[{"ratingKey":"901","title":"Swim Beats","leafCount":1}]}}"""
      url == "https://plex.example:32400/playlists/901/items" ||
        url == "https://plex.example:32400/library/metadata/501" ->
        """{"MediaContainer":{"title":"Swim Beats","Metadata":[{"ratingKey":"501","title":"Chapter One","grandparentTitle":"Author","parentTitle":"Book","parentRatingKey":"500","duration":1800000,"viewOffset":$plexRemoteOffsetMs,"Media":[{"container":"m4b","Part":[{"key":"/library/parts/99/1700/book.m4b","container":"m4b","size":45000000}]}]}]}}"""

      // LibriVox
      url.startsWith(LIBRIVOX_API) ->
        """{"books":[{"id":"52","title":"Pride and Prejudice","authors":[{"first_name":"Jane","last_name":"Austen"}],"totaltime":"11:35:26","language":"English","url_rss":"http://librivox.org/rss/52"}]}"""

      else -> error("Unexpected request: $method $url")
    }
  }

  override suspend fun rss(url: String): RssFeed = RssFeed("Feed", emptyList())

  override suspend fun originalAvailable(episode: Episode): Boolean = episode.key in downloadedKeys

  override suspend fun downloadOriginal(
    episode: Episode,
    onProgress: (downloaded: Long, total: Long) -> Unit,
  ) {
    downloads += episode.audioUrl
    downloadedHeaders[episode.audioUrl] = episode.downloadHeaders
    downloadedKeys += episode.key
  }

  override suspend fun prepare(episode: Episode, sections: List<Section>) {
    downloadedKeys += episode.key
    readySections += sections.map { it.id }
  }

  override suspend fun available(section: Section): Boolean = section.id in readySections

  override suspend fun export(sections: List<Section>, target: String, manifest: String) {}
}
