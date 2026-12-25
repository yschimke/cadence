package ee.schimke.cadence.sync

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.*

val RelativePathTest by testSuite {
  test("accepts nested audio paths") {
    assertEquals("root/podcasts/episode.mp3", joinDirectory("root", "podcasts/episode.mp3"))
  }

  for (path in
    listOf("", "../escape", "a/../../escape", "/etc/passwd", "C:/audio", "a\\b", "a//b", "a/./b")) {
    test("rejects the path '$path'") {
      assertFailsWith<IllegalArgumentException> { safeRelativePath(path) }
    }
  }
}
