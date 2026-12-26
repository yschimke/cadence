package ee.schimke.cadence.podcasts

import de.infix.testBalloon.framework.core.testSuite
import java.io.File
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.test.assertFalse
import kotlin.test.assertTrue

val HeadphoneStorageTest by testSuite {
  test("storage counts as connected only while it is really there") {
    val media = createTempDirectory("cadence-media").toRealPath().toFile()
    try {
      val target = File(media, "swim")
      var mounted = false
      val fileStore = { path: Path ->
        if (mounted && path == target.toPath()) "headphones" else "computer"
      }
      assertFalse(isHeadphoneStorageMounted(target, fileStore), "missing")
      target.mkdirs()
      assertFalse(isHeadphoneStorageMounted(target, fileStore), "a leftover, empty mount point")
      mounted = true
      assertTrue(isHeadphoneStorageMounted(target, fileStore), "a mounted volume")
      mounted = false
      File(target, "Cadence").mkdirs()
      File(target, "Cadence/.cadence-owner").writeText("cadence-podcasts-v1")
      assertTrue(isHeadphoneStorageMounted(target, fileStore), "holds Cadence's copy")
    } finally {
      media.deleteRecursively()
    }
  }
}
