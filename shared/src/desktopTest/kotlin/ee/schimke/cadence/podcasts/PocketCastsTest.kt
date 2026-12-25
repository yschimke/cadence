package ee.schimke.cadence.podcasts

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.*
import kotlinx.serialization.json.*

/** Response shapes follow the web player's API as observed on 2026-10-28; the data is synthetic. */
val PocketCastsTest by
  testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    testFixture {
      object {
        fun episode(
          uuid: String,
          duration: Int,
          playedUpTo: Int,
          url: String = "https://cdn.example/$uuid.mp3",
          fileType: String = "audio/mpeg",
          isDeleted: Boolean = false,
        ) =
          """{"uuid":"$uuid","url":"$url","title":"Episode $uuid","duration":$duration,"playedUpTo":$playedUpTo,"fileType":"$fileType","playingStatus":2,"isDeleted":$isDeleted,"podcastUuid":"p1","podcastTitle":"Show"}"""

        val episodes =
          mapOf(
            "e1" to episode("e1", 3000, 600),
            "e2" to episode("e2", 1800, 0, "https://cdn.example/e2.m4a?ad=1", "audio/x-m4a"),
            "e3" to episode("e3", 1200, 100, isDeleted = true),
            "e4" to episode("e4", 0, 0),
            "e5" to episode("e5", 900, 30, url = "http://cdn.example/e5.mp3"),
          )

        val upNext =
          """{"serverModified":1,"episodes":[
      {"uuid":"e1","title":"Episode e1","url":"https://cdn.example/e1.mp3","podcast":"p1","published":"2026-10-01"},
      {"uuid":"e2","title":"Episode e2","url":"https://cdn.example/e2.m4a?ad=1","podcast":"p1","published":"2026-10-02"}],
      "episodeSync":[{"uuid":"e1","playedUpTo":600,"duration":3000}]}"""

        val playlists =
          """{"playlists":[
      {"uuid":"manual","title":"Commute","manual":true,"showArchived":false,"isDeleted":false,"episodeOrder":["e3","e2","e1"],"episodes":[]},
      {"uuid":"smart","title":"New releases","manual":false,"isDeleted":false,"episodeOrder":[],"episodes":[]},
      {"uuid":"gone","title":"Old","manual":true,"isDeleted":true,"episodeOrder":["e1"]}]}"""

        val inProgress =
          """{"total":3,"episodes":[${episodes.getValue("e1")},${episodes.getValue("e4")},${episodes.getValue("e5")}]}"""

        inner class FakeServer : PocketCastsServer {
          var email: String? = null
          private val api = ApiPlatform()

          override suspend fun session() = email

          override suspend fun signIn(email: String, password: String) = email.also {
            this.email = it
          }

          override suspend fun call(path: String, method: String, body: String?): String {
            if (email == null) throw PodcastProblem("Sign in to Pocket Casts again", 401)
            return api.request(
              POCKET_CASTS_API + path,
              method,
              mapOf("Authorization" to "Bearer a1"),
              body,
            )
          }

          override suspend fun signOut() {
            email = null
          }
        }

        /** [pocketCasts] with a Libro.fm library of two books, recording what audio is kept. */
        inner class BothPlatform(private val pocketCasts: ApiPlatform) :
          PodcastPlatform by pocketCasts {
          val kept = mutableListOf<List<String>>()

          private fun book(isbn: String, title: String) =
            """{"title":"$title","authors":["A. Writer"],"isbn":"$isbn","audiobook_info":{"duration":3600}}"""

          override suspend fun request(
            url: String,
            method: String,
            headers: Map<String, String>,
            body: String?,
          ): String {
            if (!url.startsWith(LIBRO_FM_API))
              return pocketCasts.request(url, method, headers, body)
            val path = url.removePrefix(LIBRO_FM_API)
            return when {
              path == "/oauth/token" -> """{"access_token":"t1"}"""
              path == "/api/v10/library?page=1" ->
                """{"page":1,"total_pages":1,"audiobooks":[${book(B1, "One")},${book(B2, "Two")}]}"""
              path.endsWith("/packaged_m4b") ->
                """{"m4b_url":"https://s3.example/${path.split('/')[4]}.m4b?sig=1"}"""
              else -> error("Unexpected $path")
            }
          }

          override suspend fun pruneAudio(episodes: List<Episode>) {
            kept += episodes.map { it.id }
          }
        }

        inner class ApiPlatform(override val pocketCastsServer: PocketCastsServer? = null) :
          PodcastPlatform {
          override val splitFormats = setOf("mp3", "m4a")
          override val description = "Fixture"
          var saved: String? = null
          var validToken = "a1"
          var refreshes = true
          var outage = false
          var playlistsBody = playlists
          var archiveFails = false
          var upNextBody = upNext
          var newReleases = """{"episodes":[]}"""
          val bodies = mutableMapOf<String, String>()
          val headers = mutableListOf<String>()
          val episodeReads = mutableListOf<String>()
          var extraEpisodes = mapOf<String, String>()

          override suspend fun readState() = saved

          override suspend fun saveState(state: String) {
            saved = state
          }

          override suspend fun request(
            url: String,
            method: String,
            headers: Map<String, String>,
            body: String?,
          ): String {
            assertTrue(url.startsWith(POCKET_CASTS_API))
            val path = url.removePrefix(POCKET_CASTS_API)
            body?.let { bodies[path] = it }
            when (path) {
              "/user/login_pocket_casts" ->
                return """{"email":"","uuid":"u1","accessToken":"a1","tokenType":"Bearer","expiresIn":3600,"refreshToken":"r1"}"""
              "/user/token" ->
                if (refreshes)
                  return """{"accessToken":"$validToken","tokenType":"Bearer","expiresIn":3600}"""
                else if (outage) error("Connection reset")
                else throw PodcastProblem("The server rejected the request (HTTP 400).", 400)
            }
            val auth = headers.getValue("Authorization")
            if (auth != "Bearer $validToken")
              throw PodcastProblem("The server refused the sign-in.", 401)
            this.headers += auth
            return when (path) {
              "/up_next/list" -> upNextBody
              "/user/in_progress" -> inProgress
              "/user/playlists" -> playlistsBody.also { assertEquals("GET", method) }
              "/user/episode" -> {
                val uuid =
                  Json.parseToJsonElement(body!!).jsonObject.getValue("uuid").jsonPrimitive.content
                episodeReads += uuid
                extraEpisodes[uuid] ?: episodes.getValue(uuid)
              }
              "/sync/update_episode",
              "/up_next/sync" -> "{}"
              "/sync/update_episodes_archive" -> if (archiveFails) error("HTTP 500") else "{}"
              "/user/new_releases" -> newReleases
              else -> error("Unexpected $path")
            }
          }

          override suspend fun rss(url: String) = error("No feeds")

          override suspend fun prepare(episode: Episode, sections: List<Section>) {}

          override suspend fun available(section: Section) = false

          override suspend fun export(sections: List<Section>, target: String, manifest: String) {}
        }
      }
    } asContextForEach
      {
        test("cookie and token responses become a session") {
          val session =
            pocketCastsSession(
              """{"accessToken":"a1","tokenType":"Bearer","expiresIn":3600,"refreshToken":"r1"}""",
              1_000,
            )
          assertEquals(PocketCastsSession("a1", "r1", 3_601_000, ""), session)
          // A refresh may omit the refresh token; the previous one is kept.
          assertEquals(
            "r1",
            pocketCastsSession("""{"accessToken":"a2"}""", 0, session).refreshToken,
          )
          assertFailsWith<PodcastProblem> { pocketCastsSession("""{"errorMessage":"no"}""", 0) }
        }

        test("signs in and imports up next in progress and manual playlists") {
          val platform = ApiPlatform()
          val controller = PodcastController(platform)
          controller.signInPocketCasts("listener@example.com", "secret")
          val login =
            Json.parseToJsonElement(platform.bodies.getValue("/user/login_pocket_casts")).jsonObject
          assertEquals("webplayer", login.getValue("scope").jsonPrimitive.content)
          assertEquals("a1", controller.state.value.pocketCasts.accessToken)
          assertEquals("listener@example.com", controller.state.value.pocketCasts.email)
          // Smart and deleted playlists aren't offered.
          assertEquals(
            listOf("Up Next", "In progress", "Commute"),
            controller.pocketCastsLists.value.map { it.title },
          )

          controller.importPocketCasts(POCKET_CASTS_UP_NEXT, 5)
          var playlist = controller.state.value.library.playlist!!
          assertEquals("Pocket Casts Up Next", playlist.name)
          assertEquals(listOf("e1", "e2"), playlist.episodes.map { it.id })
          assertEquals(600_000, playlist.episodes[0].positionMs)
          // Up Next had no length for e2, so it was read from the episode.
          assertEquals(1_800_000, playlist.episodes[1].durationMs)
          assertEquals("m4a", playlist.episodes[1].extension)
          assertEquals(listOf("e2"), platform.episodeReads)

          controller.importPocketCasts(POCKET_CASTS_IN_PROGRESS, 5)
          playlist = controller.state.value.library.playlist!!
          // e4 has no length and e5 isn't HTTPS.
          assertEquals(listOf("e1"), playlist.episodes.map { it.id })

          controller.importPocketCasts("manual", 5)
          playlist = controller.state.value.library.playlist!!
          assertEquals("Commute", playlist.name)
          // The archived member is hidden, as in the player.
          assertEquals(listOf("e2", "e1"), playlist.episodes.map { it.id })
          assertTrue(platform.headers.all { it == "Bearer a1" })

          // The library remembers where it came from, so it can refresh from there.
          assertEquals(PodcastSourceKind.PocketCasts, controller.state.value.library.source)
          assertEquals("manual", controller.state.value.library.sourceList)
          assertTrue(controller.canRefresh)
          controller.refreshSource()
          assertEquals("Commute", controller.state.value.library.playlist!!.name)
          controller.removeSource()
          assertNull(controller.state.value.library.playlist)
          assertTrue(controller.state.value.pocketCasts.signedIn)

          controller.signOutPocketCasts()
          assertFalse(controller.state.value.pocketCasts.signedIn)
          assertTrue(controller.pocketCastsLists.value.isEmpty())
          assertFailsWith<PodcastProblem> { controller.importPocketCasts(POCKET_CASTS_UP_NEXT, 5) }
          Unit
        }

        test("an expired token is refreshed once and saved") {
          val platform = ApiPlatform()
          platform.validToken = "a2"
          val controller = PodcastController(platform)
          controller.usePocketCastsCookie(
            """{"accessToken":"a1","tokenType":"Bearer","expiresIn":3600,"refreshToken":"r1"}""",
          )
          val refresh = Json.parseToJsonElement(platform.bodies.getValue("/user/token")).jsonObject
          assertEquals("refresh_token", refresh.getValue("grant_type").jsonPrimitive.content)
          assertEquals("r1", refresh.getValue("refresh_token").jsonPrimitive.content)
          assertEquals("a2", controller.state.value.pocketCasts.accessToken)
          assertTrue("\"a2\"" in platform.saved!!)

          // An outage while refreshing keeps the session for the next attempt.
          platform.validToken = "a3"
          platform.refreshes = false
          platform.outage = true
          assertFails { controller.refreshPocketCastsLists() }
          assertEquals("a2", controller.state.value.pocketCasts.accessToken)

          // A rejected refresh signs out rather than retrying forever.
          platform.outage = false
          platform.validToken = "a3"
          platform.refreshes = false
          assertFailsWith<PodcastProblem> { controller.refreshPocketCastsLists() }
          assertFalse(controller.state.value.pocketCasts.signedIn)
          Unit
        }

        test("skipped and archived members dont use up the episode count") {
          val platform = ApiPlatform()
          val archived = (1..6).map { "a$it" }
          platform.extraEpisodes = archived.associateWith { episode(it, 600, 0, isDeleted = true) }
          platform.playlistsBody =
            """{"playlists":[{"uuid":"manual","title":"Commute","manual":true,"showArchived":false,"episodeOrder":${(archived + listOf("e4", "e2", "e1")).map { "\"$it\"" }}}]}"""
          val controller = PodcastController(platform)
          controller.signInPocketCasts("listener@example.com", "secret")
          controller.importPocketCasts("manual", 2)
          assertEquals(
            listOf("e2", "e1"),
            controller.state.value.library.playlist!!.episodes.map { it.id },
          )
        }

        test("playlist members missing from the order are still imported") {
          val platform = ApiPlatform()
          platform.playlistsBody =
            """{"playlists":[{"uuid":"manual","title":"Swim","manual":true,"showArchived":false,"episodeOrder":[],"episodes":[{"episode":"e2","podcast":"p1"},{"episode":"e1","podcast":"p1"}]}]}"""
          val controller = PodcastController(platform)
          controller.signInPocketCasts("listener@example.com", "secret")
          controller.importPocketCasts("manual", 5)
          assertEquals(
            listOf("e2", "e1"),
            controller.state.value.library.playlist!!.episodes.map { it.id },
          )
        }

        test("an empty or all archived playlist imports and fills on refresh") {
          val platform = ApiPlatform()
          platform.extraEpisodes = mapOf("a1" to episode("a1", 600, 0, isDeleted = true))
          platform.playlistsBody =
            """{"playlists":[{"uuid":"manual","title":"Swim","manual":true,"showArchived":false,"episodeOrder":["a1"]}]}"""
          val controller = PodcastController(platform)
          controller.signInPocketCasts("listener@example.com", "secret")
          // Archived members are hidden, so the playlist imports as empty rather than failing.
          controller.importPocketCasts("manual", 5)
          assertEquals("Swim", controller.state.value.library.playlist!!.name)
          assertTrue(controller.state.value.library.playlist!!.episodes.isEmpty())
          assertEquals("manual", controller.state.value.library.sourceList)

          // Archived members stay out even when the playlist shows them in Pocket Casts.
          platform.playlistsBody =
            """{"playlists":[{"uuid":"manual","title":"Swim","manual":true,"showArchived":true,"episodeOrder":["a1"]}]}"""
          controller.importPocketCasts("manual", 5)
          assertTrue(controller.state.value.library.playlist!!.episodes.isEmpty())

          // Preparing it has nothing to do, rather than failing (and the overnight refresh
          // retrying).
          controller.prepare()
          assertTrue(controller.state.value.library.manifests.isEmpty())

          // A playlist with no members at all imports too.
          platform.playlistsBody =
            """{"playlists":[{"uuid":"manual","title":"Swim","manual":true,"showArchived":false,"episodeOrder":[]}]}"""
          controller.importPocketCasts("manual", 5)
          assertTrue(controller.state.value.library.playlist!!.episodes.isEmpty())

          // A capture that lists members without their details isn't taken as empty.
          val capture = buildJsonArray {
            addJsonObject {
              put("path", "/user/playlists")
              put(
                "body",
                """{"playlists":[{"uuid":"manual","title":"Swim","manual":true,"episodeOrder":["e1"]}]}""",
              )
            }
          }
          val captured = PodcastController(ApiPlatform())
          captured.usePocketCastsCapture(capture.toString())
          val problem = assertFailsWith<PodcastProblem> { captured.importPocketCasts("manual", 5) }
          assertEquals(
            "Couldn't read the episodes in Swim. Open it in Pocket Casts.",
            problem.message,
          )

          // Members past the read limit aren't known to be archived, so that isn't empty either.
          val many = (1..1001).map { "a$it" }
          platform.extraEpisodes = many.associateWith { episode(it, 600, 0, isDeleted = true) }
          platform.playlistsBody =
            """{"playlists":[{"uuid":"manual","title":"Swim","manual":true,"episodeOrder":${many.map { "\"$it\"" }}}]}"""
          assertFailsWith<PodcastProblem> { controller.importPocketCasts("manual", 5) }
          platform.extraEpisodes = mapOf("a1" to episode("a1", 600, 0, isDeleted = true))

          // Once episodes are added in Pocket Casts, a refresh picks them up.
          platform.playlistsBody =
            """{"playlists":[{"uuid":"manual","title":"Swim","manual":true,"showArchived":false,"episodeOrder":["a1","e2"]}]}"""
          controller.importPocketCasts("manual", 5)
          assertEquals(
            listOf("e2"),
            controller.state.value.library.playlist!!.episodes.map { it.id },
          )
        }

        test("a list with nothing playable still fails") {
          val platform = ApiPlatform()
          platform.extraEpisodes = mapOf("x1" to episode("x1", 0, 0))
          platform.playlistsBody =
            """{"playlists":[{"uuid":"manual","title":"Swim","manual":true,"showArchived":false,"episodeOrder":["x1"]}]}"""
          val controller = PodcastController(platform)
          controller.signInPocketCasts("listener@example.com", "secret")
          val problem =
            assertFailsWith<PodcastProblem> { controller.importPocketCasts("manual", 5) }
          assertEquals("None of Swim has HTTPS audio with a known length", problem.message)
        }

        test("captured player responses import without a token") {
          val capture = buildJsonArray {
            addJsonObject {
              put("path", "/user/playlists")
              put("body", playlists)
            }
            listOf("e1", "e2", "e3").forEach { uuid ->
              addJsonObject {
                put("path", "/user/episode")
                put("body", episodes.getValue(uuid))
              }
            }
          }
          val platform = ApiPlatform()
          val controller = PodcastController(platform)
          controller.usePocketCastsCapture(capture.toString())
          // Up Next and In progress weren't loaded by the player, so only the playlist is offered.
          assertEquals(listOf("Commute"), controller.pocketCastsLists.value.map { it.title })
          controller.importPocketCasts("manual", 5)
          assertEquals(
            listOf("e2", "e1"),
            controller.state.value.library.playlist!!.episodes.map { it.id },
          )
          assertTrue(platform.bodies.isEmpty())
          assertFailsWith<PodcastProblem> { controller.usePocketCastsCapture("[]") }
          Unit
        }

        test("a server keeps the sign in for every browser") {
          val server = FakeServer()
          val first = PodcastController(ApiPlatform(server))
          first.load()
          assertFalse(first.state.value.pocketCasts.signedIn)
          first.signInPocketCasts("listener@example.com", "secret")
          assertEquals(
            PocketCastsSession(email = "listener@example.com", server = true),
            first.state.value.pocketCasts,
          )
          assertEquals(
            listOf("Up Next", "In progress", "Commute"),
            first.pocketCastsLists.value.map { it.title },
          )
          first.importPocketCasts(POCKET_CASTS_UP_NEXT, 5)
          assertEquals(
            listOf("e1", "e2"),
            first.state.value.library.playlist!!.episodes.map { it.id },
          )

          // Another browser is signed in as soon as it loads, with no tokens of its own.
          val second = PodcastController(ApiPlatform(server))
          second.load()
          assertTrue(second.state.value.pocketCasts.signedIn)
          assertEquals("listener@example.com", second.state.value.pocketCasts.email)

          // When the server loses the sign-in, the browser says so and stops offering lists.
          server.email = null
          assertFailsWith<PodcastProblem> { first.refreshPocketCastsLists() }
          assertFalse(first.state.value.pocketCasts.signedIn)
          assertTrue(first.pocketCastsLists.value.isEmpty())

          server.email = "listener@example.com"
          second.signOutPocketCasts()
          assertNull(server.email)
          assertFalse(second.state.value.pocketCasts.signedIn)
          Unit
        }

        /** Holds the sign-in and calls through an [ApiPlatform], as a Wasmo would. */
        test("up next changes use the official client shape") {
          val episode =
            pocketCastsToEpisode(pocketCastsEpisodes(episodes.getValue("e1")).single())!!
          assertEquals("p1", episode.pocketCastsPodcast)
          val body =
            Json.parseToJsonElement(pocketCastsUpNextChange(UP_NEXT_REMOVE, episode, "p1", 42))
              .jsonObject
          assertEquals("2", body.getValue("version").jsonPrimitive.content)
          val change =
            body.getValue("upNext").jsonObject.getValue("changes").jsonArray.single().jsonObject
          assertEquals(4, change.getValue("action").jsonPrimitive.int)
          assertEquals("e1", change.getValue("uuid").jsonPrimitive.content)
          assertEquals("p1", change.getValue("podcast").jsonPrimitive.content)
          assertEquals(42, change.getValue("modified").jsonPrimitive.long)
          val archive = Json.parseToJsonElement(pocketCastsArchiveBody("e1", "p1")).jsonObject
          assertTrue(archive.getValue("archive").jsonPrimitive.boolean)
          assertEquals(
            "e1",
            archive
              .getValue("episodes")
              .jsonArray
              .single()
              .jsonObject
              .getValue("uuid")
              .jsonPrimitive
              .content,
          )
        }

        test("fresh skips played archived unplayable and already queued") {
          val played = episode("e6", 600, 600).replace("\"playingStatus\":2", "\"playingStatus\":3")
          val body =
            """{"episodes":[${episodes.getValue("e1")},${episodes.getValue("e2")},${episodes.getValue("e3")},${episodes.getValue("e5")},$played]}"""
          val inQueue =
            pocketCastsToEpisode(pocketCastsEpisodes(episodes.getValue("e1")).single())!!.key
          assertEquals(listOf("e2"), pocketCastsFresh(body, setOf(inQueue)).map { it.id })
        }

        test("archiving marks played leaves up next and drops the episode") {
          val platform = ApiPlatform()
          val controller = PodcastController(platform)
          controller.signInPocketCasts("listener@example.com", "secret")
          controller.importPocketCasts(POCKET_CASTS_UP_NEXT, 5)
          assertTrue(controller.canArchive)
          val e1 = controller.state.value.library.playlist!!.episodes.first()

          assertTrue(controller.run { archiveEpisode(e1.key) })
          assertEquals("Archived Episode e1", controller.status.value)
          val played =
            Json.parseToJsonElement(platform.bodies.getValue("/sync/update_episode")).jsonObject
          assertEquals(3, played.getValue("status").jsonPrimitive.int)
          val removed =
            Json.parseToJsonElement(platform.bodies.getValue("/up_next/sync"))
              .jsonObject
              .getValue("upNext")
              .jsonObject
              .getValue("changes")
              .jsonArray
              .single()
              .jsonObject
          assertEquals(UP_NEXT_REMOVE, removed.getValue("action").jsonPrimitive.int)
          assertEquals(
            listOf("e2"),
            controller.state.value.library.playlist!!.episodes.map { it.id },
          )

          // Archive is best effort: played and out of Up Next still counts, even on a server error.
          platform.archiveFails = true
          val e2 = controller.state.value.library.playlist!!.episodes.single()
          assertTrue(controller.run { archiveEpisode(e2.key) })
          assertEquals("Marked Episode e2 played in Pocket Casts", controller.status.value)
        }

        test("fresh episodes can be added to up next or dismissed") {
          val platform = ApiPlatform()
          platform.newReleases =
            """{"episodes":[${episode("n1", 600, 0)},${episode("n2", 700, 0)},${episodes.getValue("e1")}]}"""
          val controller = PodcastController(platform)
          controller.signInPocketCasts("listener@example.com", "secret")
          controller.importPocketCasts(POCKET_CASTS_UP_NEXT, 5)
          controller.refreshSource()
          // e1 is already in Up Next.
          assertEquals(listOf("n1", "n2"), controller.state.value.freshToReview.map { it.id })

          val (n1, n2) = controller.state.value.freshToReview
          assertTrue(controller.run { addFresh(n1.key) })
          val added =
            Json.parseToJsonElement(platform.bodies.getValue("/up_next/sync"))
              .jsonObject
              .getValue("upNext")
              .jsonObject
              .getValue("changes")
              .jsonArray
              .single()
              .jsonObject
          assertEquals(UP_NEXT_PLAY_LAST, added.getValue("action").jsonPrimitive.int)
          assertEquals("n1", controller.state.value.library.playlist!!.episodes.last().id)
          // The added episode isn't prepared, so the library is no longer ready to copy.
          assertFalse(controller.state.value.readyForDevice())

          assertTrue(controller.run { dismissFresh(n2.key) })
          assertTrue(controller.state.value.freshToReview.isEmpty())

          // Dismissed releases don't use up the limit, and the dismissal is kept while still
          // listed.
          platform.newReleases =
            """{"episodes":[${episode("n2", 700, 0)},${(3..30).joinToString(",") { episode("n$it", 600, 0) }}]}"""
          controller.refreshFresh()
          assertEquals(20, controller.state.value.fresh.size)
          assertEquals("n3", controller.state.value.freshToReview.first().id)
          assertEquals(setOf(n2.key), controller.state.value.dismissedFresh)

          // An Up Next with nothing playable fails the import, but new releases still refresh
          // first.
          platform.newReleases = """{"episodes":[${episode("n40", 600, 0)}]}"""
          platform.upNextBody =
            """{"serverModified":1,"episodes":[{"uuid":"e4","title":"Episode e4","url":"https://cdn.example/e4.mp3","podcast":"p1"}],"episodeSync":[]}"""
          assertFalse(controller.run { refreshSource() })
          assertEquals(listOf("n40"), controller.state.value.fresh.map { it.id })
          platform.upNextBody = upNext

          // Other lists take new episodes on this phone only, and keep them across a refresh.
          controller.importPocketCasts(POCKET_CASTS_IN_PROGRESS, 5)
          assertTrue(controller.canAddFresh)
          platform.newReleases = """{"episodes":[${episode("n50", 600, 0)}]}"""
          controller.refreshFresh()
          platform.bodies.remove("/up_next/sync")
          val n50 = controller.state.value.freshToReview.single()
          assertTrue(controller.run { addFresh(n50.key) })
          assertNull(platform.bodies["/up_next/sync"])
          assertEquals("n50", controller.state.value.library.playlist!!.episodes.last().id)
          controller.importPocketCasts(POCKET_CASTS_IN_PROGRESS, 5)
          assertEquals("n50", controller.state.value.library.playlist!!.episodes.last().id)
          assertEquals(listOf("n50"), controller.state.value.library.added.map { it.id })
        }

        test("the whole list is shown and the next moves up on archive") {
          val platform = ApiPlatform()
          val controller = PodcastController(platform)
          controller.signInPocketCasts("listener@example.com", "secret")
          // Only one is synced, but the rest of Up Next is listed.
          controller.importPocketCasts(POCKET_CASTS_UP_NEXT, 1)
          val library = controller.state.value.library
          assertEquals(listOf("e1"), library.playlist!!.episodes.map { it.id })
          assertEquals(listOf("e2"), library.upcoming.map { it.id })
          assertEquals(listOf("e1", "e2"), library.allEpisodes.map { it.id })

          // Archiving makes room, and the next one moves up without another read of Up Next.
          platform.upNextBody = """{"serverModified":1,"episodes":[],"episodeSync":[]}"""
          assertTrue(controller.run { archiveEpisode(library.playlist!!.episodes.single().key) })
          val after = controller.state.value.library
          assertEquals(listOf("e2"), after.playlist!!.episodes.map { it.id })
          assertTrue(after.upcoming.isEmpty())
        }

        test("pocket casts episodes have artwork") {
          val episode =
            pocketCastsToEpisode(
              pocketCastsEpisodes("""{"episodes":[${episodes.getValue("e1")}]}""").single(),
            )!!
          assertEquals(
            "https://static.pocketcasts.com/discover/images/200/p1.jpg",
            episode.artworkUrl,
          )
        }

        test("libro fm audiobooks sit beside pocket casts") {
          val platform = BothPlatform(ApiPlatform())
          val controller = PodcastController(platform)
          controller.signInPocketCasts("listener@example.com", "secret")
          controller.importPocketCasts(POCKET_CASTS_UP_NEXT, 1)
          controller.signInLibroFm("me@example.com", "secret")
          assertEquals(
            PodcastSourceKind.LibroFm,
            pairedKind(controller.state.value.library, PodcastProvider.LibroFm),
          )

          controller.importSecond(PodcastSourceKind.LibroFm, LIBRO_FM_LIBRARY, 1)
          var library = controller.state.value.library
          assertEquals(PodcastSourceKind.PocketCasts, library.source)
          assertEquals(PodcastSourceKind.LibroFm, library.second!!.kind)
          // The main source's episodes first, then the second's; each keeps its own waiting list.
          assertEquals(listOf("e1", B1), library.playlist!!.episodes.map { it.id })
          assertEquals(listOf("e2"), library.upcoming.map { it.id })
          assertEquals(listOf(B2), library.second!!.upcoming.map { it.id })
          assertEquals(listOf("e1", B1), platform.kept.last())

          // A refresh reads both, and the book's local position survives it.
          val book = library.playlist!!.episodes[1]
          controller.setEpisodePosition(book.key, 60_000)
          controller.refreshSource()
          library = controller.state.value.library
          assertEquals(listOf("e1", B1), library.playlist!!.episodes.map { it.id })
          assertEquals(60_000, library.playlist!!.episodes[1].positionMs)

          // Archiving a Pocket Casts episode moves its own next one up, ahead of the book.
          assertTrue(controller.canArchive)
          assertFalse(controller.canArchive(book))
          assertFalse(controller.run { archiveEpisode(book.key) })
          assertTrue(controller.run { archiveEpisode(library.playlist!!.episodes.first().key) })
          library = controller.state.value.library
          assertEquals(listOf("e2", B1), library.playlist!!.episodes.map { it.id })
          assertEquals(listOf(B2), library.second!!.upcoming.map { it.id })

          // Saved and read back as is.
          val restored = PodcastController(platform)
          restored.load()
          assertEquals(library, restored.state.value.library)

          // Removing the second source leaves the main one.
          controller.removeSecondSource()
          library = controller.state.value.library
          assertNull(library.second)
          assertEquals(listOf("e2"), library.playlist!!.episodes.map { it.id })
          assertEquals(listOf("e2"), platform.kept.last())

          // Choosing Libro.fm as the main source replaces Pocket Casts, as before.
          controller.importSecond(PodcastSourceKind.LibroFm, LIBRO_FM_LIBRARY, 1)
          controller.importLibroFm(LIBRO_FM_LIBRARY, 2)
          library = controller.state.value.library
          assertEquals(PodcastSourceKind.LibroFm, library.source)
          assertNull(library.second)
          assertEquals(listOf(B1, B2), library.playlist!!.episodes.map { it.id })
          // And Pocket Casts can then go beside it (the fixture's Up Next still lists both).
          controller.importSecond(PodcastSourceKind.PocketCasts, POCKET_CASTS_UP_NEXT, 5)
          assertEquals(
            listOf(B1, B2, "e1", "e2"),
            controller.state.value.library.playlist!!.episodes.map { it.id },
          )
        }
      }
  }

private const val B1 = "9780000000001"
private const val B2 = "9780000000002"
