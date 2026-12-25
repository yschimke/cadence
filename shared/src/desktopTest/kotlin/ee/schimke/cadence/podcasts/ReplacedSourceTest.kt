package ee.schimke.cadence.podcasts

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.*

val ReplacedSourceTest by testSuite {
  test("another service replaces the connected one") {
    assertEquals("Pocket Casts", replacedSource(pocketCasts, PodcastProvider.LibroFm))
    assertEquals("Pocket Casts", replacedSource(pocketCasts, PodcastProvider.Rss))
  }

  test("the same service or nothing connected replaces nothing") {
    assertNull(replacedSource(pocketCasts, PodcastProvider.PocketCasts))
    assertNull(replacedSource(PodcastLibrary(), PodcastProvider.LibroFm))
    // A saved export and an Overcast paste both come in through the same option.
    val overcast = pocketCasts.copy(source = PodcastSourceKind.Overcast)
    assertNull(replacedSource(overcast, PodcastProvider.Export))
  }
}

private val pocketCasts =
  PodcastLibrary(
    playlist = PlaylistSnapshot(name = "Up Next", episodes = emptyList()),
    source = PodcastSourceKind.PocketCasts,
  )
