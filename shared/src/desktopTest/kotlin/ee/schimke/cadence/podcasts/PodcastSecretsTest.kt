package ee.schimke.cadence.podcasts

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

val PodcastSecretsTest by testSuite {
  test("splits signed in sessions out and merges them back") {
    val state =
      LocalPodcastState(
        target = "headset",
        pocketCasts = PocketCastsSession(accessToken = "a", refreshToken = "r", email = "e"),
        libroFm = LibroFmSession(accessToken = "l", email = "e"),
      )
    val split = PodcastSecrets.split(podcastJson.encodeToString(state))

    assertTrue(split.changed)
    assertFalse(split.library.contains("\"r\""))
    assertFalse(split.library.contains("pocketCasts"))
    val withoutSessions = podcastJson.decodeFromString<LocalPodcastState>(split.library)
    assertEquals(
      state.copy(pocketCasts = PocketCastsSession(), libroFm = LibroFmSession()),
      withoutSessions,
    )

    val merged = PodcastSecrets.merge(split.library, split.secrets)
    assertEquals(state, podcastJson.decodeFromString<LocalPodcastState>(merged))
  }

  test("signed out sessions are not secrets") {
    val split = PodcastSecrets.split(podcastJson.encodeToString(LocalPodcastState()))
    assertNull(split.secrets)
    assertTrue(split.changed)
    assertFalse(PodcastSecrets.split(split.library).changed)
  }

  test("keeps only the signed in session") {
    val state = LocalPodcastState(libroFm = LibroFmSession(accessToken = "l"))
    val split = PodcastSecrets.split(podcastJson.encodeToString(state))
    assertFalse(split.secrets!!.contains("pocketCasts"))
    assertEquals(
      state,
      podcastJson.decodeFromString(PodcastSecrets.merge(split.library, split.secrets)),
    )
  }
}
