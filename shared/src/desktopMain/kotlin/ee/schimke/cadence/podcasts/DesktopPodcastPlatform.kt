package ee.schimke.cadence.podcasts

import androidx.compose.runtime.*
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardCopyOption.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

@Composable
actual fun rememberPodcastPlatform(): PodcastPlatform = remember {
  DesktopPodcastPlatform(File(System.getProperty("user.home"), ".cadence/podcasts"))
}

open class DesktopPodcastPlatform(root: File) : FilePodcastPlatform(root) {
  override val splitFormats = setOf("mp3", "m4a")
  override val description =
    "Desktop: HTTPS audio downloads and FFmpeg MP3 or AAC/M4A segmentation. Select the OS-mounted headphone volume for USB copying. FFmpeg must be installed separately."

  override suspend fun prepare(episode: Episode, all: List<Section>) =
    withContext(Dispatchers.IO) {
      if (all.all { available(it) }) return@withContext
      // Original tracks are copied as they are; only the rest is cut or copied whole.
      if (episode.trackMs.isNotEmpty()) cachedSource(episode)
      val sections = copyTracks(episode, all)
      if (sections.isEmpty()) return@withContext
      val whole =
        sections.size == 1 && sections[0].startMs == 0L && sections[0].endMs == episode.durationMs
      if (whole) {
        copyWhole(episode, sections.single())
        return@withContext
      }

      try {
        val probe =
          ProcessBuilder("ffmpeg", "-version")
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        check(probe.waitFor(10, TimeUnit.SECONDS) && probe.exitValue() == 0)
      } catch (_: Exception) {
        throw PodcastProblem("Install FFmpeg on PATH to prepare chunks, or choose unsplit audio.")
      }
      val source = cachedSource(episode)
      sections.forEach { section ->
        if (available(section)) return@forEach
        val output = audio(section)
        output.parentFile!!.mkdirs()
        val format = section.fileName.substringAfterLast('.')
        val temp = File(output.parentFile, output.name + ".part." + format)
        try {
          val process =
            ProcessBuilder(
                "ffmpeg",
                "-nostdin",
                "-v",
                "error",
                "-y",
                "-i",
                source.path,
                "-ss",
                (section.startMs / 1000.0).toString(),
                "-t",
                ((section.endMs - section.startMs) / 1000.0).toString(),
                "-map",
                "0:a:0",
                "-vn",
                "-map_metadata",
                "-1",
                "-codec:a",
                if (format == "mp3") "libmp3lame" else "aac",
                "-b:a",
                "128k",
                temp.path,
              )
              .redirectError(ProcessBuilder.Redirect.DISCARD)
              .redirectOutput(ProcessBuilder.Redirect.DISCARD)
              .start()
          try {
            check(process.waitFor(30, TimeUnit.MINUTES) && process.exitValue() == 0)
          } finally {
            if (process.isAlive) process.destroyForcibly()
          }
          require(temp.length() > 0)
          replacePodcastFile(temp, output)
        } finally {
          temp.delete()
        }
      }
    }

  override suspend fun export(sections: List<Section>, target: String, manifest: String) =
    export(sections, target, manifest) { _, _ -> }

  override suspend fun export(
    sections: List<Section>,
    target: String,
    manifest: String,
    onProgress: (copied: Long, total: Long) -> Unit,
  ) =
    withContext(Dispatchers.IO) {
      try {
        copyToVolume(sections, target, manifest, onProgress)
      } catch (e: IllegalArgumentException) {
        // Cadence's own checks: their messages say what's wrong with the folder.
        throw PodcastProblem(
          e.message?.takeUnless { it == "Failed requirement." }
            ?: "The Cadence folder on the headphones isn't a plain folder Cadence can copy into",
        )
      } catch (e: java.nio.file.FileSystemException) {
        throw headphoneStorageProblem(target, e) ?: e
      }
    }

  /**
   * USB discovery lists every device, hubs and keyboards included, so watch for the volume itself.
   */
  override fun storageConnected(target: String): Flow<Boolean> = flow {
    while (true) {
      emit(isHeadphoneStorageMounted(File(target)))
      delay(2_000)
    }
  }
    .distinctUntilChanged()
    .flowOn(Dispatchers.IO)

  override suspend fun storageSpace(target: String): StorageSpace? =
    withContext(Dispatchers.IO) {
      try {
        Files.getFileStore(File(target).toPath()).let {
          StorageSpace(it.totalSpace, it.usableSpace)
        }
      } catch (_: java.io.IOException) {
        null
      }
    }

  /**
   * Unexpected failures land in a generic "check network, permissions…" message, so print them
   * where someone running Cadence from a terminal, or reading its log, can see the real cause.
   */
  override fun reportFailure(error: Throwable) {
    System.err.println("Cadence: operation failed")
    error.printStackTrace()
  }

  private fun copyToVolume(
    sections: List<Section>,
    target: String,
    manifest: String,
    onProgress: (copied: Long, total: Long) -> Unit,
  ) {
    val volume = File(target).toPath().toRealPath()
    require(Files.isDirectory(volume))
    val path = volume.resolve("Cadence")
    if (!Files.exists(path, NOFOLLOW_LINKS)) Files.createDirectory(path)
    require(!Files.isSymbolicLink(path) && Files.isDirectory(path, NOFOLLOW_LINKS))
    // An older Cadence/podcasts shows Cadence made this folder, even if files it kept remain.
    val migrated = removeLegacyPodcastsFolder(path)
    val marker = path.resolve(".cadence-owner")
    if (!Files.exists(marker, NOFOLLOW_LINKS)) {
      Files.list(path).use {
        require(migrated || !it.findAny().isPresent) {
          "The Cadence folder on the headphones holds files Cadence did not put there. Move them out, then try again"
        }
      }
      Files.writeString(
        marker,
        "cadence-podcasts-v1",
        java.nio.file.StandardOpenOption.CREATE_NEW,
      )
    }
    require(!Files.isSymbolicLink(marker) && Files.readString(marker) == "cadence-podcasts-v1")
    fun commit(parent: java.nio.file.Path, name: String, write: (java.nio.file.Path) -> Unit) {
      val destination = parent.resolve(name)
      require(!Files.isSymbolicLink(destination))
      val temp = Files.createTempFile(parent, ".cadence-", ".tmp")
      try {
        write(temp)
        Files.move(
          temp,
          destination,
          REPLACE_EXISTING,
        ) // FAT volumes may not support ATOMIC_MOVE.
      } finally {
        Files.deleteIfExists(temp)
      }
    }
    val folders = podcastExportFolders(sections, manifest)
    // Stale episodes go first, which also frees room on a nearly full volume for the new ones.
    pruneStaleAudio(path, podcastExportPaths(sections, folders), folders.values.toSet())
    val totalBytes = sections.sumOf { audio(it).length().coerceAtLeast(0L) }
    var copiedBytes = 0L
    if (totalBytes > 0) onProgress(0L, totalBytes)
    val destinations = mutableMapOf<String, java.nio.file.Path>()
    val buffer = ByteArray(64 * 1024)
    sections.forEach { section ->
      val show = folders[section.fileName]
      val destination =
        if (show == null) path
        else
          destinations.getOrPut(show) {
            val dir = path.resolve(show)
            if (!Files.exists(dir, NOFOLLOW_LINKS)) Files.createDirectory(dir)
            require(!Files.isSymbolicLink(dir) && Files.isDirectory(dir, NOFOLLOW_LINKS))
            val owner = dir.resolve(".cadence-owner")
            if (!Files.exists(owner, NOFOLLOW_LINKS)) {
              Files.list(dir).use {
                require(!it.findAny().isPresent) {
                  "The ${dir.fileName} folder on the headphones holds files Cadence did not put there. Move them out, then try again"
                }
              }
              Files.writeString(
                owner,
                "cadence-podcasts-v1",
                java.nio.file.StandardOpenOption.CREATE_NEW,
              )
            }
            require(
              !Files.isSymbolicLink(owner) && Files.readString(owner) == "cadence-podcasts-v1",
            )
            dir
          }
      commit(destination, section.fileName) { temp ->
        audio(section).inputStream().use { input ->
          Files.newOutputStream(temp).use { output ->
            while (true) {
              val read = input.read(buffer)
              if (read < 0) break
              output.write(buffer, 0, read)
              copiedBytes += read
              if (totalBytes > 0) onProgress(copiedBytes, totalBytes)
            }
          }
        }
      }
    }
    // Commit manifest last; a failed transfer never advertises a completed new manifest.
    commit(path, "cadence-manifest.json") { Files.writeString(it, manifest) }
    if (totalBytes > 0) onProgress(totalBytes, totalBytes)
  }

  /**
   * Earlier versions copied into `Cadence/podcasts`; removes what they put there. True when that
   * folder was Cadence's.
   */
  private fun removeLegacyPodcastsFolder(cadence: java.nio.file.Path): Boolean {
    fun owned(dir: java.nio.file.Path): Boolean {
      val owner = dir.resolve(".cadence-owner")
      return Files.isDirectory(dir, NOFOLLOW_LINKS) &&
        Files.isRegularFile(owner, NOFOLLOW_LINKS) &&
        Files.readString(owner) == "cadence-podcasts-v1"
    }
    fun entries(dir: java.nio.file.Path) = Files.list(dir).use { it.toList() }
    fun clear(dir: java.nio.file.Path) =
      entries(dir).forEach {
        val name = it.fileName.toString()
        if (
          Files.isRegularFile(it, NOFOLLOW_LINKS) &&
            (isCadenceAudioFile(name) || name == "cadence-manifest.json")
        )
          Files.delete(it)
      }
    fun removeIfOnlyMarker(dir: java.nio.file.Path) {
      if (entries(dir).all { it.fileName.toString() == ".cadence-owner" }) {
        Files.deleteIfExists(dir.resolve(".cadence-owner"))
        Files.delete(dir)
      }
    }
    val legacy = cadence.resolve("podcasts").takeIf { owned(it) } ?: return false
    entries(legacy)
      .filter { owned(it) }
      .forEach {
        clear(it)
        removeIfOnlyMarker(it)
      }
    clear(legacy)
    removeIfOnlyMarker(legacy)
    return true
  }

  /**
   * Removes Cadence audio files that aren't in [keep] from the owned podcasts folder and its owned
   * show folders, then any show folder left holding only its owner marker. Anything not named like
   * Cadence audio, and any folder without Cadence's marker, is left alone.
   */
  private fun pruneStaleAudio(
    root: java.nio.file.Path,
    keep: Set<String>,
    keepFolders: Set<String>,
  ) {
    fun entries(dir: java.nio.file.Path) = Files.list(dir).use { it.toList() }
    fun prune(dir: java.nio.file.Path, prefix: String) =
      entries(dir).forEach { entry ->
        val name = entry.fileName.toString()
        if (
          Files.isRegularFile(entry, NOFOLLOW_LINKS) &&
            isCadenceAudioFile(name) &&
            "$prefix$name" !in keep
        )
          Files.delete(entry)
      }
    prune(root, "")
    entries(root)
      .filter { Files.isDirectory(it, NOFOLLOW_LINKS) && !Files.isSymbolicLink(it) }
      .forEach { dir ->
        val owner = dir.resolve(".cadence-owner")
        val owned =
          Files.isRegularFile(owner, NOFOLLOW_LINKS) &&
            Files.readString(owner) == "cadence-podcasts-v1"
        if (!owned) return@forEach
        val name = dir.fileName.toString()
        prune(dir, "$name/")
        if (
          name !in keepFolders && entries(dir).all { it.fileName.toString() == ".cadence-owner" }
        ) {
          Files.delete(owner)
          Files.delete(dir)
        }
      }
  }
}

/**
 * Whether [target] is there to copy to: the root of a mounted volume, or a folder Cadence has
 * copied into before. A mount point left behind after unplugging is an empty folder on the same
 * filesystem as its parent, so existing isn't enough.
 */
internal fun isHeadphoneStorageMounted(
  target: File,
  fileStore: (java.nio.file.Path) -> Any = Files::getFileStore,
): Boolean =
  try {
    target.isDirectory &&
      (File(target, "Cadence/.cadence-owner").isFile ||
        target.toPath().toRealPath().let { path ->
          // A Windows drive has no parent: it is only there while mounted.
          path.parent == null || fileStore(path) != fileStore(path.parent)
        })
  } catch (_: java.io.IOException) {
    false
  }

/**
 * A readable [PodcastProblem] for a filesystem error while copying to [target], or null when it
 * isn't one people can act on.
 */
internal fun headphoneStorageProblem(
  target: String,
  error: java.nio.file.FileSystemException,
): PodcastProblem? {
  val reason = error.reason.orEmpty()
  return when {
    error is java.nio.file.NoSuchFileException && !File(target).exists() ->
      PodcastProblem("The headphone storage at $target isn't available. Plug it in, then try again")
    error is java.nio.file.AccessDeniedException ||
      reason.contains("not permitted", ignoreCase = true) ->
      PodcastProblem(
        "Cadence isn't allowed to write to $target. " +
          (if (System.getProperty("os.name").orEmpty().startsWith("Mac"))
            "Allow Cadence in System Settings › Privacy & Security › Files and Folders (Removable Volumes), then try again"
          else
            "Check the drive is mounted for your user and isn't write-protected, then try again"),
      )
    reason.contains("read-only", ignoreCase = true) ->
      PodcastProblem(
        "The headphone storage at $target is read-only. Remount it writable, then try again",
      )
    reason.contains("no space", ignoreCase = true) ->
      PodcastProblem("The headphone storage at $target is full")
    else -> null
  }
}
