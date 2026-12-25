package ee.schimke.cadence.podcasts

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import java.io.File
import java.nio.file.Files
import kotlin.test.*

val DesktopPodcastTest by
  testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    test("five minute chunks produce playable audio and short tail") {
      val root = Files.createTempDirectory("cadence-five-minute-test").toFile()
      try {
        val fixture = File(root, "tone.mp3")
        command(
          "ffmpeg",
          "-nostdin",
          "-v",
          "error",
          "-f",
          "lavfi",
          "-i",
          "sine=frequency=440:sample_rate=8000",
          "-t",
          "301",
          "-c:a",
          "libmp3lame",
          fixture.path,
        )
        val platform =
          object : DesktopPodcastPlatform(File(root, "app")) {
            override suspend fun download(
              episode: Episode,
              destination: File,
              onProgress: (Long, Long) -> Unit,
            ) {
              destination.parentFile!!.mkdirs()
              fixture.copyTo(destination, overwrite = true)
            }
          }
        val source = episode.copy(durationMs = 301_000, positionMs = 0, extension = "mp3")
        val sections =
          segment(
            source,
            Segmentation(splitAtPosition = false, chunkMinutes = 5, chunkFormat = "m4a"),
          )
        assertEquals(listOf(300_000L, 1_000L), sections.map { it.endMs - it.startMs })
        platform.prepare(source, sections)
        for (section in sections) {
          val output = File(root, "app/audio/${section.fileName}")
          assertTrue(platform.available(section))
          assertTrue(
            command("ffmpeg", "-nostdin", "-v", "error", "-i", output.path, "-f", "null", "-")
              .isEmpty(),
          )
          val duration =
            command(
                "ffprobe",
                "-v",
                "error",
                "-show_entries",
                "format=duration",
                "-of",
                "default=noprint_wrappers=1:nokey=1",
                output.path,
              )
              .trim()
              .toDouble()
          assertTrue(kotlin.math.abs(duration - (section.endMs - section.startMs) / 1000.0) < 0.25)
        }
      } finally {
        root.deleteRecursively()
      }
    }

    test("real audio clipping and owned folder export") {
      val root = Files.createTempDirectory("cadence-podcast-test").toFile()
      try {
        val fixture = File(root, "tone.wav")
        command(
          "ffmpeg",
          "-nostdin",
          "-v",
          "error",
          "-f",
          "lavfi",
          "-i",
          "sine=frequency=440:sample_rate=44100",
          "-t",
          "2",
          fixture.path,
        )
        var downloads = 0
        val platform =
          object : DesktopPodcastPlatform(File(root, "app")) {
            override suspend fun download(
              episode: Episode,
              destination: File,
              onProgress: (Long, Long) -> Unit,
            ) {
              downloads++
              destination.parentFile!!.mkdirs()
              fixture.copyTo(destination, overwrite = true)
            }
          }
        val sections = segment(episode, Segmentation(chunkFormat = "m4a"))
        assertFalse(platform.originalAvailable(episode))
        platform.downloadOriginal(episode)
        assertTrue(platform.originalAvailable(episode))
        platform.downloadOriginal(episode)
        platform.prepare(episode, sections)
        assertEquals(1, downloads, "download and processing must reuse the cached original")
        assertTrue(sections.all { platform.available(it) })
        for (section in sections) {
          val output = File(root, "app/audio/${section.fileName}")
          val inspection = command("ffmpeg", "-nostdin", "-i", output.path, "-f", "null", "-")
          assertTrue(inspection.contains("Audio: aac"), inspection)
          assertTrue(Regex("Duration: 00:00:01\\.[0-9]{2}").containsMatchIn(inspection), inspection)
        }
        val target = File(root, "usb").apply { mkdirs() }
        File(target, "personal.mp3").writeText("keep me")
        platform.export(sections, target.path, "{\"schema\":1}")
        assertEquals("keep me", File(target, "personal.mp3").readText())
        assertEquals(
          "cadence-podcasts-v1",
          File(target, "Cadence/.cadence-owner").readText(),
        )
        assertTrue(sections.all { File(target, "Cadence/${it.fileName}").length() > 0 })
        val showEpisode = episode.copy(podcastId = "show-id", podcastTitle = "Example Show")
        val grouped =
          deviceManifest(
            PodcastLibrary(
              manifests =
                listOf(Manifest(showEpisode, Segmentation(chunkFormat = "m4a"), sections)),
            ),
          )
        platform.export(sections, target.path, podcastJson.encodeToString(grouped))
        val showFolder = File(target, "Cadence/${grouped.episodes.single().folder}")
        assertTrue(sections.all { File(showFolder, it.fileName).length() > 0 })
        assertTrue(
          sections.none { File(target, "Cadence/${it.fileName}").exists() },
          "flat copies from the old layout are deleted once the episode moves into its show folder",
        )
        assertEquals("keep me", File(target, "personal.mp3").readText())
        assertTrue(
          sections[0].fileName < sections[1].fileName,
        ) // Headphone filename order follows the timeline.
        File(target, "Cadence/.cadence-owner").delete()
        assertFailsWith<PodcastProblem> { platform.export(sections, target.path, "{}") }
        assertEquals("keep me", File(target, "personal.mp3").readText())
        // MP3 is a genuine alternate encoding, never a renamed M4A.
        val mp3 = segment(episode, Segmentation(chunkFormat = "mp3"))
        platform.prepare(episode, mp3)
        assertEquals(1, downloads, "changing output format should reuse the original")
        platform.prepare(episode, mp3)
        assertEquals(1, downloads, "preparing again should reuse completed files")
        assertTrue(
          command(
              "ffmpeg",
              "-nostdin",
              "-i",
              File(root, "app/audio/${mp3[0].fileName}").path,
              "-f",
              "null",
              "-",
            )
            .contains("Audio: mp3"),
        )
        platform.pruneAudio(listOf(episode))
        assertTrue(mp3.all { platform.available(it) })
        platform.pruneAudio(emptyList())
        assertTrue(mp3.none { platform.available(it) })
        assertTrue(File(root, "app/source").listFiles().orEmpty().isEmpty())
      } finally {
        root.deleteRecursively()
      }
    }

    test("export rejects symlink outside owned directory") {
      val root = Files.createTempDirectory("cadence-symlink-test").toFile()
      try {
        val outside = File(root, "outside").apply { mkdirs() }
        val target = File(root, "usb").apply { mkdirs() }
        Files.createSymbolicLink(File(target, "Cadence").toPath(), outside.toPath())
        assertFailsWith<PodcastProblem> {
          DesktopPodcastPlatform(File(root, "app")).export(emptyList(), target.path, "{}")
        }
        assertTrue(outside.listFiles()!!.isEmpty())
      } finally {
        root.deleteRecursively()
      }
    }

    test("export replaces the old podcasts folder") {
      val root = Files.createTempDirectory("cadence-legacy-test").toFile()
      try {
        val target = File(root, "usb").apply { mkdirs() }
        val legacy = File(target, "Cadence/podcasts").apply { mkdirs() }
        File(legacy, ".cadence-owner").writeText("cadence-podcasts-v1")
        File(legacy, "cadence-manifest.json").writeText("{}")
        val show = File(legacy, "Show-12345678").apply { mkdirs() }
        File(show, ".cadence-owner").writeText("cadence-podcasts-v1")
        File(show, "show-000000000001-${"a".repeat(64)}.mp3").writeText("old audio")
        DesktopPodcastPlatform(File(root, "app")).export(emptyList(), target.path, "{}")
        assertFalse(legacy.exists(), "the old Cadence/podcasts level is removed")
        assertEquals("cadence-podcasts-v1", File(target, "Cadence/.cadence-owner").readText())
        assertEquals("{}", File(target, "Cadence/cadence-manifest.json").readText())
      } finally {
        root.deleteRecursively()
      }
    }

    test("export migrates past files the old podcasts folder keeps") {
      val root = Files.createTempDirectory("cadence-legacy-kept-test").toFile()
      try {
        val target = File(root, "usb").apply { mkdirs() }
        val legacy = File(target, "Cadence/podcasts").apply { mkdirs() }
        File(legacy, ".cadence-owner").writeText("cadence-podcasts-v1")
        File(legacy, "show-000000000001-${"a".repeat(64)}.mp3").writeText("old audio")
        File(legacy, "notes.txt").writeText("mine")
        val platform = DesktopPodcastPlatform(File(root, "app"))
        platform.export(emptyList(), target.path, "{}")
        platform.export(emptyList(), target.path, "{}")
        assertEquals("mine", File(legacy, "notes.txt").readText())
        assertFalse(File(legacy, "show-000000000001-${"a".repeat(64)}.mp3").exists())
        assertEquals("{}", File(target, "Cadence/cadence-manifest.json").readText())
      } finally {
        root.deleteRecursively()
      }
    }

    test("export reports cumulative byte progress") {
      val root = Files.createTempDirectory("cadence-desktop-progress-test").toFile()
      try {
        val appDir = File(root, "app")
        val target = File(root, "usb").apply { mkdirs() }
        val platform = DesktopPodcastPlatform(appDir)
        val id1 = "a".repeat(64)
        val id2 = "b".repeat(64)
        val section1 = Section(id1, "ep1", "v1", 0, 1_000, "show-000000000001-$id1.mp3")
        val section2 = Section(id2, "ep1", "v1", 1_000, 2_000, "show-000000000002-$id2.mp3")
        // 100 KB each (> 64 KB buffer) so both sections emit multiple progress callbacks.
        val chunkSize = 100 * 1024
        File(appDir, "audio")
          .apply { mkdirs() }
          .also { dir ->
            File(dir, section1.fileName).writeBytes(ByteArray(chunkSize) { 1 })
            File(dir, section2.fileName).writeBytes(ByteArray(chunkSize) { 2 })
          }
        val updates = mutableListOf<Pair<Long, Long>>()
        platform.export(listOf(section1, section2), target.path, "{}") { copied, total ->
          updates += copied to total
        }
        val expectedTotal = (chunkSize * 2).toLong()
        assertEquals(0L to expectedTotal, updates.first())
        assertEquals(expectedTotal to expectedTotal, updates.last())
        assertTrue(updates.size >= 4, "Expected chunked progress updates, got $updates")
        assertTrue(
          updates.zipWithNext().all { (a, b) -> a.first <= b.first && a.second == b.second },
          "Progress must be monotonic with constant total: $updates",
        )
      } finally {
        root.deleteRecursively()
      }
    }

    test("storage errors say what to do instead of a generic failure") {
      val target = Files.createTempDirectory("cadence-storage-errors").toFile()
      try {
        val denied =
          headphoneStorageProblem(target.path, java.nio.file.AccessDeniedException(target.path))
        assertTrue(
          denied!!.message!!.startsWith("Cadence isn't allowed to write to ${target.path}"),
        )
        val eperm =
          headphoneStorageProblem(
            target.path,
            java.nio.file.FileSystemException(target.path, null, "Operation not permitted"),
          )
        assertTrue(eperm!!.message!!.startsWith("Cadence isn't allowed to write to"))
        val readOnly =
          headphoneStorageProblem(
            target.path,
            java.nio.file.FileSystemException(target.path, null, "Read-only file system"),
          )
        assertTrue(readOnly!!.message!!.contains("is read-only"))
        val gone = File(target, "unplugged").path
        assertTrue(
          headphoneStorageProblem(gone, java.nio.file.NoSuchFileException(gone))!!
            .message!!
            .contains("isn't available"),
        )
        // Anything else keeps the generic message, and is reported.
        assertNull(
          headphoneStorageProblem(
            target.path,
            java.nio.file.FileSystemException(target.path, null, "Input/output error"),
          ),
        )
      } finally {
        target.deleteRecursively()
      }
    }

    test("a foreign cadence folder is reported readably") {
      val root = Files.createTempDirectory("cadence-foreign-folder").toFile()
      try {
        val target = File(root, "usb").apply { mkdirs() }
        File(target, "Cadence").mkdirs()
        File(target, "Cadence/song.mp3").writeText("mine")
        val problem =
          assertFailsWith<PodcastProblem> {
            DesktopPodcastPlatform(File(root, "app")).export(emptyList(), target.path, "{}")
          }
        assertTrue(problem.message!!.contains("holds files Cadence did not put there"))
        assertEquals("mine", File(target, "Cadence/song.mp3").readText())
      } finally {
        root.deleteRecursively()
      }
    }
  }

private val episode =
  Episode(
    "fixture",
    "one",
    "Test tone",
    "https://example.com/tone.wav",
    2_000,
    1_000,
    "1",
    "tone-v1",
    "wav",
  )

private fun command(vararg args: String): String {
  val process = ProcessBuilder(*args).redirectErrorStream(true).start()
  val text = process.inputStream.bufferedReader().readText()
  check(process.waitFor() == 0) { text }
  return text
}
