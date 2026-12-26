package ee.schimke.cadence.desktop

import de.infix.testBalloon.framework.core.testSuite
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertFalse
import kotlin.test.assertTrue

val SingleInstanceTest by testSuite {
  test("a second Cadence asks the first to show itself") {
    val folder = Files.createTempDirectory("cadence")
    val socket = folder.resolve("running.sock")
    try {
      // Left behind by a crash.
      Files.createFile(socket)
      SingleInstance(socket).use { first ->
        val asked = CountDownLatch(1)
        first.onAnotherStarted = asked::countDown
        assertTrue(first.claim())
        assertFalse(SingleInstance(socket).claim())
        assertTrue(asked.await(10, TimeUnit.SECONDS))
      }
      SingleInstance(socket).use { assertTrue(it.claim()) }
    } finally {
      folder.toFile().deleteRecursively()
    }
  }
}
