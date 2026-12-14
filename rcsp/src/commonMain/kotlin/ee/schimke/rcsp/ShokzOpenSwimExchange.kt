package ee.schimke.rcsp

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Sends [request] and reads frames until its reply arrives, skipping everything else: the headset
 * also sends unprompted notifications, such as one each time the local track changes.
 *
 * [writeFrame] and [readFrame] may block their thread, which coroutine cancellation cannot
 * interrupt. So when [timeout] expires, [close] is called from another thread to make them throw,
 * and the connection cannot be used again. The deadline holds even if the caller is cancelled.
 */
internal suspend fun exchangeShokzOpenSwim(
  request: ShokzOpenSwimEnvelope,
  timeout: Duration = 5.seconds,
  writeFrame: (ByteArray) -> Unit,
  readFrame: () -> ByteArray,
  close: () -> Unit,
): ShokzOpenSwimEnvelope =
  withContext(NonCancellable) {
    val expired = CompletableDeferred<Unit>()
    val skipped = mutableSetOf<String>()
    val watchdog =
      launch(Dispatchers.Default) {
        delay(timeout)
        expired.complete(Unit)
        runCatching(close)
      }
    try {
      writeFrame(ShokzOpenSwimCodec.encode(request))
      while (!expired.isCompleted) {
        val frame = readFrame()
        // A frame that fails its checksum cannot be identified, so it is not the reply either.
        val envelope = runCatching { ShokzOpenSwimCodec.decode(frame) }.getOrNull()
        if (envelope != null && envelope.isReplyTo(request)) return@withContext envelope
        skipped += envelope?.command?.hex() ?: "unreadable frame"
      }
      throw noReply(request, timeout, skipped)
    } catch (e: Exception) {
      throw if (expired.isCompleted) noReply(request, timeout, skipped) else e
    } finally {
      watchdog.cancel()
    }
  }

/**
 * Whether this is the headset's reply to [request]: the request's command word with the high bit
 * set, as in the captured `0x40` query and its `0x8040` reply. Captured notifications leave that
 * bit clear (`0x06`, `0x09`, `0x11`).
 *
 * The state query is the only exchange captured on both sides. Media and setter replies are
 * expected to follow the same rule, but no capture of one is checked in.
 */
private fun ShokzOpenSwimEnvelope.isReplyTo(request: ShokzOpenSwimEnvelope): Boolean {
  val requested = request.command ?: return false
  return ShokzOpenSwimCodec.isResponse(this) && command == (requested or REPLY_BIT)
}

/** The payload's eighth little-endian word, which names the operation. */
private val ShokzOpenSwimEnvelope.command: Int?
  get() =
    if (payload.size < COMMAND_OFFSET + Int.SIZE_BYTES) null
    else
      (3 downTo 0).fold(0) { word, i ->
        (word shl 8) or payload[COMMAND_OFFSET + i].toUByte().toInt()
      }

private fun noReply(request: ShokzOpenSwimEnvelope, timeout: Duration, skipped: Set<String>) =
  IllegalStateException(
    "No reply to OpenSwim command ${request.command?.hex()} within $timeout" +
      if (skipped.isEmpty()) "" else " (skipped: ${skipped.joinToString()})",
  )

private fun Int.hex(): String = "0x" + toUInt().toString(16)

private const val COMMAND_OFFSET = 7 * Int.SIZE_BYTES
private const val REPLY_BIT = 0x8000
