package ee.schimke.cadence.platform

import de.infix.testBalloon.framework.core.testSuite
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFalse

val WithoutMessagesTest by testSuite {
  test("keeps types and frames but drops messages") {
    val secret = "https://cdn.example/episode.mp3?token=abc123"
    val original = IllegalStateException("Copy failed for $secret", IOException("ENOSPC $secret"))
    val reported = withoutMessages(original)

    assertEquals(IllegalStateException::class.java.name, reported.message)
    assertEquals(IOException::class.java.name, reported.cause?.message)
    assertEquals(original.stackTrace.toList(), reported.stackTrace.toList())
    assertFalse(reported.stackTraceToString().contains("token"))
  }
}
