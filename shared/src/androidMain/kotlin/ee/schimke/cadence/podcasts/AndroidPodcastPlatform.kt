package ee.schimke.cadence.podcasts

import ee.schimke.cadence.home.headphoneSyncStep
import ee.schimke.cadence.home.needsAttention
import ee.schimke.cadence.home.syncHeadline
import ee.schimke.cadence.home.syncSourceLine
import ee.schimke.cadence.home.widgetButton
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.documentfile.provider.DocumentFile
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.transformer.*
import androidx.media3.transformer.Composition
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import ee.schimke.cadence.auth.AndroidCredentialVault
import ee.schimke.cadence.auth.CredentialManagerRestoreKeyEscrow
import ee.schimke.cadence.auth.CredentialVault
import ee.schimke.cadence.data.toUri
import ee.schimke.cadence.metro.AppGraphProvider
import ee.schimke.cadence.platform.reportNonFatal
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath

@Composable
actual fun rememberPodcastPlatform(): PodcastPlatform {
  val context = LocalContext.current.applicationContext
  return remember(context) { AndroidPodcastPlatform.from(context) }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@SingleIn(AppScope::class)
open class AndroidPodcastPlatform
@Inject
constructor(
  private val context: Context,
  private val vault: CredentialVault,
) : FilePodcastPlatform(File(context.filesDir, "podcasts")) {
  constructor(
    context: Context,
  ) : this(context, AndroidCredentialVault.create(context, CredentialManagerRestoreKeyEscrow(context)))

  private val sharedController by lazy { PodcastController(this) }

  /** Whether the stored sessions couldn't be read yet ([CredentialVault.Lookup.Pending]). */
  @Volatile private var secretsPending = false

  override fun controller(): PodcastController = sharedController

  /**
   * The library, with the Pocket Casts and Libro.fm sessions read back from the credential vault,
   * which keeps them encrypted and restores them with the app on a new phone. A library from before
   * the vault, with the sessions in the clear, moves them in.
   */
  override suspend fun readState(): String? {
    val stored = super.readState() ?: return null
    val split = runCatching { PodcastSecrets.split(stored) }.getOrNull() ?: return stored
    if (split.changed) {
      split.secrets?.let { vault.put(AndroidCredentialVault.PODCASTS_SLOT, it) }
      super.saveState(split.library)
    }
    val secrets =
      split.secrets
        ?: when (val lookup = vault.lookup(AndroidCredentialVault.PODCASTS_SLOT)) {
          is CredentialVault.Lookup.Found -> lookup.secret
          CredentialVault.Lookup.Pending -> {
            // A restored phone whose escrow can't answer yet: the sessions read as signed out
            // for now, and the next launch tries again.
            secretsPending = true
            null
          }
          CredentialVault.Lookup.Absent -> null
        }
    return runCatching { PodcastSecrets.merge(split.library, secrets) }.getOrDefault(split.library)
  }

  override suspend fun saveState(state: String) {
    val split = PodcastSecrets.split(state)
    when {
      split.secrets != null -> {
        secretsPending = false
        vault.put(AndroidCredentialVault.PODCASTS_SLOT, split.secrets)
      }
      // Sessions that only read as signed out because they're still being recovered aren't a
      // sign-out: the library saves right after loading, and that mustn't throw them away.
      !secretsPending -> vault.clear(AndroidCredentialVault.PODCASTS_SLOT)
    }
    super.saveState(split.library)
  }

  companion object {
    fun from(context: Context): AndroidPodcastPlatform {
      val app = context.applicationContext
      return (app as? AppGraphProvider)?.appGraph?.podcastPlatform ?: AndroidPodcastPlatform(app)
    }
  }

  override val splitFormats = setOf("m4a")

  fun originalForPlayback(episode: Episode): File? =
    source(episode).takeIf { it.isFile && it.length() > 0 }

  override val description =
    "Android: HTTPS downloads, Media3 AAC/M4A chunks and USB copying through the system document picker. The OS must expose the headphone volume. No raw USB block access. Keep the app open while syncing."

  override suspend fun rss(url: String) = parseAndroidRss(feedText(url))

  override suspend fun prepare(episode: Episode, all: List<Section>) {
    if (all.all { available(it) }) return
    // Original tracks are copied as they are; only the rest is cut or copied whole.
    if (episode.trackMs.isNotEmpty()) cachedSource(episode)
    val sections = copyTracks(episode, all)
    if (sections.isEmpty()) return
    val whole =
      sections.size == 1 && sections[0].startMs == 0L && sections[0].endMs == episode.durationMs
    if (sections.all { available(it) }) return
    if (whole) {
      copyWhole(episode, sections.single())
      return
    }
    require(sections.all { it.fileName.endsWith(".m4a") })
    val source = cachedSource(episode)
    for (section in sections) {
      // A stopped preparation can resume without encoding completed chunks again.
      if (available(section)) continue
      val output = audio(section)
      withContext(Dispatchers.IO) { output.parentFile!!.mkdirs() }
      val temp = File(output.parentFile, output.name + ".part.m4a")
      try {
        transform(source, section, temp)
        withContext(Dispatchers.IO) {
          require(temp.length() > 0)
          replacePodcastFile(temp, output)
        }
      } finally {
        withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { temp.delete() }
      }
    }
  }

  // Transformer must be created, started and cancelled on the same application looper.
  private suspend fun transform(source: File, section: Section, output: File) =
    withContext(Dispatchers.Main.immediate) {
      suspendCancellableCoroutine<Unit> { continuation ->
        val input =
          MediaItem.Builder()
            .setUri(android.net.Uri.fromFile(source))
            .setClippingConfiguration(
              MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(section.startMs)
                .setEndPositionMs(section.endMs)
                .build(),
            )
            .build()
        val item = EditedMediaItem.Builder(input).setRemoveVideo(true).build()
        val transformer =
          Transformer.Builder(context)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(
              object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                  if (continuation.isActive) continuation.resume(Unit)
                }

                override fun onError(
                  composition: Composition,
                  exportResult: ExportResult,
                  exportException: ExportException,
                ) {
                  if (continuation.isActive) continuation.resumeWithException(exportException)
                }
              },
            )
            .build()
        continuation.invokeOnCancellation {
          if (Looper.myLooper() == Looper.getMainLooper()) transformer.cancel()
          else Handler(Looper.getMainLooper()).post { transformer.cancel() }
        }
        try {
          transformer.start(item, output.path)
        } catch (error: Exception) {
          if (continuation.isActive) continuation.resumeWithException(error)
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
        exportTo(sections, target, manifest, onProgress)
      } catch (e: PodcastProblem) {
        throw e
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (e: Exception) {
        // The generic failure hides why a copy failed; name the cause and keep the detail in
        // logcat.
        android.util.Log.w("Cadence", "Copy to headphones failed", e)
        reportFailure(e)
        throw PodcastProblem(explainExportFailure(e, target))
      }
    }

  private fun explainExportFailure(e: Exception, target: String): String {
    val uri = target.toPath().toUri()
    val granted =
      context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
    val message =
      generateSequence<Throwable>(e) { it.cause }.mapNotNull { it.message }.joinToString(" ")
    return when {
      !granted || e is SecurityException ->
        "Cadence no longer has access to the headphone storage. Choose it again under Change headphone storage."
      e is java.io.FileNotFoundException ||
        DocumentFile.fromTreeUri(context, uri)?.exists() != true ->
        "The headphone storage isn't available. Check it's plugged in and mounted, then try again."
      message.contains("ENOSPC") || message.contains("No space", ignoreCase = true) ->
        "The headphones are full. Remove files from them, then try again."
      e is IllegalArgumentException && message.isNotBlank() -> "Couldn't copy: $message"
      else ->
        "Couldn't copy to the headphones (${e::class.simpleName}). Unplug, plug back in and try again."
    }
  }

  private fun exportTo(
    sections: List<Section>,
    target: String,
    manifest: String,
    onProgress: (copied: Long, total: Long) -> Unit,
  ) {
    val volume =
      requireNotNull(DocumentFile.fromTreeUri(context, target.toPath().toUri())) {
        "The headphone storage isn't available"
      }
    fun directory(parent: DocumentFile, name: String): DocumentFile =
      requireNotNull(parent.findFile(name) ?: parent.createDirectory(name)) {
          "Couldn't create $name on the headphones"
        }
        .also { require(it.isDirectory) { "$name on the headphones is a file, not a folder" } }
    requireVolumeRoot(target)
    val folder = directory(volume, "Cadence")
    // An older Cadence/podcasts shows Cadence made this folder, even if files it kept remain.
    val migrated = removeLegacyPodcastsFolder(folder)
    val marker = folder.findFile(".cadence-owner")
    if (marker == null) {
      require(migrated || folder.listFiles().isEmpty()) {
        "The Cadence folder on the headphones holds files Cadence did not put there. Move them out, then try again"
      }
      val created = requireNotNull(folder.createFile("application/octet-stream", ".cadence-owner"))
      requireNotNull(context.contentResolver.openOutputStream(created.uri, "wt")).use {
        it.write("cadence-podcasts-v1".toByteArray())
      }
    } else {
      require(
        context.contentResolver.openInputStream(marker.uri)?.bufferedReader()?.use {
          it.readText()
        } == "cadence-podcasts-v1",
      ) {
        "The Cadence folder on the headphones has an unexpected owner file"
      }
    }
    fun write(
      parent: DocumentFile,
      name: String,
      mime: String,
      writer: (java.io.OutputStream) -> Unit,
    ) {
      val targetFile = parent.findFile(name) ?: requireNotNull(parent.createFile(mime, name))
      require(targetFile.isFile) { "$name on the headphones is a folder, not a file" }
      requireNotNull(context.contentResolver.openFileDescriptor(targetFile.uri, "wt")).use { fd ->
        java.io.FileOutputStream(fd.fileDescriptor).use { output ->
          writer(output)
          output.flush()
          // Push the data to the stick now, so unplugging without ejecting loses less.
          runCatching { output.fd.sync() }
        }
      }
    }
    // SAF does not promise atomic replace. A failed copy is retryable and never marks readiness
    // copied.
    val folders = podcastExportFolders(sections, manifest)
    // Stale episodes go first, which also frees room on nearly full headphones for the new ones.
    pruneStaleAudio(folder, podcastExportPaths(sections, folders), folders.values.toSet())
    val totalBytes = sections.sumOf { audio(it).length().coerceAtLeast(0L) }
    var copiedBytes = 0L
    if (totalBytes > 0) onProgress(0L, totalBytes)
    val destinations = mutableMapOf<String, DocumentFile>()
    val buffer = ByteArray(64 * 1024)
    sections.forEach { section ->
      val show = folders[section.fileName]
      val destination =
        if (show == null) folder
        else
          destinations.getOrPut(show) {
            val dir = directory(folder, show)
            val owner = dir.findFile(".cadence-owner")
            if (owner == null) {
              require(dir.listFiles().isEmpty()) {
                "Existing podcast folder is not owned by Cadence"
              }
              val created =
                requireNotNull(dir.createFile("application/octet-stream", ".cadence-owner"))
              requireNotNull(context.contentResolver.openOutputStream(created.uri, "wt")).use {
                it.write("cadence-podcasts-v1".toByteArray())
              }
            } else {
              require(
                context.contentResolver.openInputStream(owner.uri)?.bufferedReader()?.use {
                  it.readText()
                } == "cadence-podcasts-v1",
              ) {
                "A podcast folder on the headphones has an unexpected owner file"
              }
            }
            dir
          }
      write(
        destination,
        section.fileName,
        if (section.fileName.endsWith(".mp3")) "audio/mpeg" else "application/octet-stream",
      ) { output ->
        audio(section).inputStream().use { input ->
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
    write(folder, "cadence-manifest.json", "application/json") { it.write(manifest.toByteArray()) }
    if (totalBytes > 0) onProgress(totalBytes, totalBytes)
  }

  /**
   * The headphones only find shows a couple of folders down from the drive root, so a copy into a
   * folder picked inside the drive (say PODCASTS) lands where they never look.
   */
  private fun requireVolumeRoot(target: String) {
    val treeId = android.provider.DocumentsContract.getTreeDocumentId(target.toPath().toUri())
    if (treeId.substringAfter(':', "").isNotEmpty()) {
      val folder = treeId.substringAfterLast('/').substringAfter(':')
      throw PodcastProblem(
        "Cadence was given the $folder folder rather than the whole headphone drive. Choose the drive itself under Change headphone storage."
      )
    }
  }

  /**
   * Earlier versions copied into `Cadence/podcasts`; removes what they put there. True when that
   * folder was Cadence's.
   */
  private fun removeLegacyPodcastsFolder(cadence: DocumentFile): Boolean {
    fun owned(dir: DocumentFile) =
      dir.isDirectory &&
        dir.findFile(".cadence-owner")?.let { owner ->
          context.contentResolver.openInputStream(owner.uri)?.bufferedReader()?.use {
            it.readText()
          }
        } == "cadence-podcasts-v1"
    val legacy = cadence.findFile("podcasts")?.takeIf { owned(it) } ?: return false
    fun clear(dir: DocumentFile) =
      dir.listFiles().forEach { entry ->
        val name = entry.name ?: return@forEach
        if (entry.isFile && (isCadenceAudioFile(name) || name == "cadence-manifest.json"))
          check(entry.delete()) { "Couldn't remove an old episode from the headphones" }
      }
    fun removeIfOnlyMarker(dir: DocumentFile) {
      if (dir.listFiles().all { it.name == ".cadence-owner" }) dir.delete()
    }
    legacy.listFiles().filter { owned(it) }.forEach {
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
  private fun pruneStaleAudio(root: DocumentFile, keep: Set<String>, keepFolders: Set<String>) {
    fun owned(dir: DocumentFile): Boolean {
      val owner = dir.findFile(".cadence-owner")?.takeIf { it.isFile } ?: return false
      return context.contentResolver.openInputStream(owner.uri)?.bufferedReader()?.use {
        it.readText()
      } == "cadence-podcasts-v1"
    }
    fun prune(dir: DocumentFile, prefix: String) =
      dir.listFiles().forEach { entry ->
        val name = entry.name ?: return@forEach
        if (entry.isFile && isCadenceAudioFile(name) && "$prefix$name" !in keep)
          check(entry.delete()) { "Couldn't remove an old episode from the headphones" }
      }
    prune(root, "")
    root
      .listFiles()
      .filter { it.isDirectory && owned(it) }
      .forEach { dir ->
        val name = dir.name ?: return@forEach
        prune(dir, "$name/")
        if (name !in keepFolders && dir.listFiles().all { it.name == ".cadence-owner" })
          dir.delete()
      }
  }

  override suspend fun readDeviceManifest(target: String): DeviceManifest? =
    withContext(Dispatchers.IO) {
      runCatching {
        val root =
          DocumentFile.fromTreeUri(context, target.toPath().toUri()) ?: return@runCatching null
        val file =
          root.findFile("Cadence")?.let { cadence ->
            cadence.findFile("cadence-manifest.json")
              ?: cadence.findFile("podcasts")?.findFile("cadence-manifest.json")
          } ?: return@runCatching null
        val json =
          context.contentResolver.openInputStream(file.uri)?.bufferedReader()?.use { it.readText() }
            ?: return@runCatching null
        podcastJson.decodeFromString<DeviceManifest>(json).takeIf { it.schema == 1 }
      }
        .getOrNull()
    }

  // Apps can't unmount USB storage; the system's Eject is in its notification and in Settings.
  override val ejectHint =
    "Before unplugging, tap Eject on the USB drive notification, or in Settings › Storage."

  override fun reportFailure(error: Throwable) = reportNonFatal(error)

  override fun publishStatus(status: String, state: LocalPodcastState) {
    val summary = podcastWidgetSummary(state)
    // The launcher can't tell whether the headphones are plugged in; plugging them in opens
    // Cadence, which shows the plugged-in step itself.
    val step = headphoneSyncStep(state, hasFolders = false, pluggedIn = false)
    val cloud = cloudSyncStatus(state, sharedController.canRefresh, supportsOriginalDownloads)
    context
      .getSharedPreferences("podcast-widget", Context.MODE_PRIVATE)
      .edit()
      .putString("status", status)
      .putBoolean("ready", state.readyForDevice())
      .putString("copied", summary.copied)
      .putString("available", summary.available)
      .putString("headline", syncHeadline(step, cloud))
      .putString("source", syncSourceLine(cloud))
      .putBoolean("attention", step.needsAttention)
      .putString("button-id", widgetButton(step, cloud)?.id)
      .putString("button-label", widgetButton(step, cloud)?.label)
      .putString("target", state.target)
      .apply()
    if (state.upToDateOnDevice())
      (context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager)
        .cancel(READY_NOTIFICATION)
    PodcastSyncWidget.updateAll(context)
    CloudSyncWidget.publish(
      context,
      state,
      sharedController.canRefresh,
      sharedController.busy.value,
      status,
    )
  }
}
