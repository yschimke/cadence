package ee.schimke.rcsp

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking

class ShokzOpenSwimExchangeTest {
  private val query = ShokzOpenSwimCommandEncoder.encode(RcspCommand.QueryMediaState)!!

  // Captured frames, byte for byte.
  private val stateReply =
    "a55a4000010100003c00d211010000003400000002000000040000000200000003000000040000004080000004000000140000000100000002000000010000000400000001000000"
      .hex()
  private val equalizerNotification =
    "a55a3400010100003000f69d010000002800000002000000040000000300000003000000040000000900000004000000080000000700000000000000"
      .hex()

  /**
   * The captured track-change notification: the reply's shape with word 4 = 3 and word 7 = 0x11.
   */
  private val trackNotification = frame(1, 52, 2, 4, 3, 3, 4, 0x11, 4, 20, 1, 38, 33, 36, 5)

  @Test
  fun `skips a track notification that arrives before the reply`() =
    runBlocking<Unit> {
      val reply = exchange(query, trackNotification, stateReply)

      assertContentEquals(stateReply.payload(), reply.payload)
    }

  @Test
  fun `skips a notification whose checksum cannot be verified`() =
    runBlocking<Unit> {
      val unverifiable =
        trackNotification.copyOf().also { it[10] = (it[10].toInt() xor 1).toByte() }

      val reply = exchange(query, unverifiable, stateReply)

      assertContentEquals(stateReply.payload(), reply.payload)
    }

  @Test
  fun `skips a reply to a different command`() =
    runBlocking<Unit> {
      val reply = exchange(query, equalizerNotification, acknowledgement(0x25), stateReply)

      assertContentEquals(stateReply.payload(), reply.payload)
    }

  @Test
  fun `does not accept a corrupt frame as the reply`() =
    runBlocking<Unit> {
      val corrupt = stateReply.copyOf().also { it[52] = (it[52].toInt() xor 1).toByte() }

      val reply = exchange(query, corrupt, stateReply)

      assertContentEquals(stateReply.payload(), reply.payload)
    }

  /**
   * No media or setter acknowledgement has been captured: this checks only that the reply-bit rule
   * applies to those commands too, at a payload length the state reply does not cover.
   */
  @Test
  fun `matches media and setter replies by command`() =
    runBlocking<Unit> {
      val commands =
        mapOf(
          RcspCommand.Pause to 4,
          RcspCommand.SelectWorkingMode(WorkingMode.LocalAudio) to 0x25,
          RcspCommand.SelectEqualizerPreset(EqualizerPreset.Vocal) to 0x0E,
        )
      for ((command, code) in commands) {
        val request = ShokzOpenSwimCommandEncoder.encode(command)!!
        val reply = exchange(request, trackNotification, acknowledgement(code))
        assertContentEquals(acknowledgement(code).payload(), reply.payload)
      }
    }

  /**
   * From `simulator/hosted/openswim.responders.json`, whose checksum real frames would not have.
   */
  @Test
  fun `accepts the simulator's acknowledgement`() =
    runBlocking<Unit> {
      val request =
        ShokzOpenSwimCommandEncoder.encode(RcspCommand.SelectWorkingMode(WorkingMode.LocalAudio))!!
      val acknowledgement =
        "a55a2c00010100002800a9f201000000200000000200000004000000010000000300000004000000258000000400000000000000"
          .hex()

      val reply = exchange(request, trackNotification, acknowledgement)

      assertContentEquals(acknowledgement.payload(), reply.payload)
    }

  @Test
  fun `closes the connection and fails when no reply arrives`() =
    runBlocking<Unit> {
      val closed = CompletableDeferred<Unit>()
      val frames = ArrayDeque(listOf(trackNotification))

      val error =
        assertFailsWith<IllegalStateException> {
          exchangeShokzOpenSwim(
            request = query,
            timeout = 50.milliseconds,
            writeFrame = {},
            // Like a BluetoothSocket read: blocks its thread until the socket is closed.
            readFrame = {
              frames.removeFirstOrNull()
                ?: runBlocking {
                  closed.await()
                  error("socket closed")
                }
            },
            close = { closed.complete(Unit) },
          )
        }

      assertTrue(closed.isCompleted)
      assertEquals("No reply to OpenSwim command 0x40 within 50ms (skipped: 0x11)", error.message)
    }

  @Test
  fun `gives up when notifications never stop`() =
    runBlocking<Unit> {
      var closed = false

      assertFailsWith<IllegalStateException> {
        exchangeShokzOpenSwim(
          request = query,
          timeout = 50.milliseconds,
          writeFrame = {},
          readFrame = { trackNotification },
          close = { closed = true },
        )
      }

      assertTrue(closed)
    }

  @Test
  fun `reports a stream failure as itself and leaves closing to the caller`() =
    runBlocking<Unit> {
      var closed = false

      val error =
        assertFailsWith<UnsupportedOperationException> {
          exchangeShokzOpenSwim(
            request = query,
            writeFrame = {},
            readFrame = { throw UnsupportedOperationException("stream ended") },
            close = { closed = true },
          )
        }

      assertEquals("stream ended", error.message)
      assertTrue(!closed)
    }

  private suspend fun exchange(
    request: ShokzOpenSwimEnvelope,
    vararg frames: ByteArray,
    timeout: Duration = 10.seconds,
  ): ShokzOpenSwimEnvelope {
    val incoming = ArrayDeque(frames.toList())
    return exchangeShokzOpenSwim(
      request = request,
      timeout = timeout,
      writeFrame = { assertContentEquals(ShokzOpenSwimCodec.encode(request), it) },
      readFrame = { incoming.removeFirst() },
      close = {},
    )
  }

  private fun acknowledgement(command: Int) = frame(1, 32, 2, 4, 1, 3, 4, 0x8000 or command, 4, 0)

  /** A headset frame with the checksum every captured frame carries. */
  private fun frame(vararg words: Int): ByteArray {
    val payload = words.flatMap { it.littleEndian(4) }.toByteArray()
    var crc = 0
    for (byte in payload) {
      crc = crc xor (byte.toInt() and 0xFF)
      repeat(8) { crc = if (crc and 1 != 0) (crc ushr 1) xor 0xA001 else crc ushr 1 }
    }
    val header =
      (payload.size + 4).littleEndian(2) +
        0x101.littleEndian(4) +
        payload.size.littleEndian(2) +
        crc.inv().littleEndian(2)
    return byteArrayOf(0xA5.toByte(), 0x5A) + header.toByteArray() + payload
  }

  private fun Int.littleEndian(size: Int): List<Byte> = List(size) { (this ushr (8 * it)).toByte() }

  private fun ByteArray.payload(): ByteArray = copyOfRange(12, size)

  private fun String.hex(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
