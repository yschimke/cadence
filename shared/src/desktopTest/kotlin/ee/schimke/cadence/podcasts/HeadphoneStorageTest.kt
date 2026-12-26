package ee.schimke.cadence.podcasts

import de.infix.testBalloon.framework.core.testSuite
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.assertFalse
import kotlin.test.assertTrue

val HeadphoneStorageTest by testSuite {
  test("storage counts as connected only while it is really there") {
    val home = createTempDirectory("cadence-home").toFile()
    try {
      val target = File(home, "swim")
      assertFalse(isHeadphoneStorageMounted(target, home), "missing")
      target.mkdirs()
      assertFalse(isHeadphoneStorageMounted(target, home), "a leftover, empty mount point")
      File(target, "Cadence").mkdirs()
      File(target, "Cadence/.cadence-owner").writeText("cadence-podcasts-v1")
      assertTrue(isHeadphoneStorageMounted(target, home), "holds Cadence's copy")
    } finally {
      home.deleteRecursively()
    }
  }
}
