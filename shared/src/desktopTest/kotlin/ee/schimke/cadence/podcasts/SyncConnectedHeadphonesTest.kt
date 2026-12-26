package ee.schimke.cadence.podcasts

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.cadence.home.HeadphoneAutoSync
import ee.schimke.cadence.home.SyncConnectedHeadphones
import java.io.File
import java.nio.file.Files
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

val SyncConnectedHeadphonesTest by
  testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    test("each download copies to headphones that stay plugged in") {
      val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
      val root = Files.createTempDirectory("cadence-auto-sync-test").toFile()
      try {
        val volume = File(root, "usb").apply { mkdirs() }
        // Mounted headphones Cadence has used before.
        File(volume, "Cadence").mkdirs()
        File(volume, "Cadence/.cadence-owner").writeText("cadence-podcasts-v1")
        val controller = PodcastController(LocalDownloads(File(root, "app")))
        controller.state.value =
          LocalPodcastState(library = library(episode(1)), target = volume.path)
        val results = mutableListOf<Boolean>()

        // Lifecycle-aware collection needs a main thread, which desktop tests don't have.
        Dispatchers.setMain(main)
        withContext(main) {
          val scene = ImageComposeScene(10, 10, coroutineContext = coroutineContext)
          try {
            scene.setContent {
              CompositionLocalProvider(LocalLifecycleOwner provides remember { Resumed() }) {
                val mounted by remember {
                  controller.platform.storageConnected(volume.path)!!
                }
                  .collectAsState(false)
                SyncConnectedHeadphones(
                  controller,
                  "usb".takeIf { mounted },
                  remember { HeadphoneAutoSync() },
                ) {
                  results += it
                }
              }
            }
            suspend fun downloadAndAwaitCopies(count: Int) {
              assertTrue(controller.run { downloadAndPrepare() }, controller.status.value)
              withTimeout(20_000) {
                while (results.size < count) {
                  scene.render(System.nanoTime())
                  delay(16)
                }
              }
              assertEquals(List(count) { true }, results, controller.status.value)
              assertEquals(count, volume.walk().count { it.extension == "mp3" })
            }

            downloadAndAwaitCopies(1)
            controller.state.value =
              controller.state.value.let {
                it.copy(
                  library = it.library.copy(playlist = library(episode(1), episode(2)).playlist),
                )
              }
            downloadAndAwaitCopies(2)
          } finally {
            scene.close()
          }
        }
      } finally {
        Dispatchers.resetMain()
        main.close()
        root.deleteRecursively()
      }
    }
  }

private class Resumed : LifecycleOwner {
  override val lifecycle =
    LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
}

/** The desktop platform with real files and copies, whose "server" is a few local bytes. */
private class LocalDownloads(private val app: File) : DesktopPodcastPlatform(app) {
  private val downloaded = mutableSetOf<String>()

  override suspend fun originalAvailable(episode: Episode) = episode.key in downloaded

  override suspend fun downloadOriginal(episode: Episode, onProgress: (Long, Long) -> Unit) {
    downloaded += episode.key
  }

  override suspend fun prepare(episode: Episode, sections: List<Section>) = sections.forEach {
    audio(it).apply { parentFile.mkdirs() }.writeText("audio")
  }
}

private fun library(vararg episodes: Episode) =
  PodcastLibrary(
    playlist = PlaylistSnapshot(name = "Swim", episodes = episodes.toList()),
    config = Segmentation(splitAtPosition = false, skipListened = false, chunkFormat = "mp3"),
  )

private fun episode(n: Int) =
  Episode(
    backend = "fixture",
    id = "$n",
    title = "Episode $n",
    audioUrl = "https://example.com/$n.mp3",
    durationMs = 60_000,
    revision = "r1",
    audioVersion = "v1",
  )
