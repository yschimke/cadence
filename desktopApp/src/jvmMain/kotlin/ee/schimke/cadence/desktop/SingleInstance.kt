package ee.schimke.cadence.desktop

import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path
import kotlin.concurrent.thread

/**
 * Keeps one Cadence per user: two would overwrite each other's library. A second one, started from
 * the menu or by the headphones connecting, asks the first to show its window through [socket].
 */
internal class SingleInstance(private val socket: Path) : AutoCloseable {
  @Volatile private var server: ServerSocketChannel? = null

  /** Called on a background thread each time another Cadence is started. */
  @Volatile var onAnotherStarted: () -> Unit = {}

  /** False when another Cadence is running: it has been asked to show itself, so this one exits. */
  fun claim(): Boolean {
    val address = UnixDomainSocketAddress.of(socket)
    try {
      SocketChannel.open(address).close()
      return false
    } catch (_: IOException) {
      // Nobody is listening: any socket file is left from a crash.
    }
    try {
      Files.createDirectories(socket.parent)
      Files.deleteIfExists(socket)
      val channel = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(address)
      server = channel
      thread(isDaemon = true, name = "single-instance") {
        try {
          while (true) {
            channel.accept().close()
            onAnotherStarted()
          }
        } catch (_: IOException) {
          // Closed.
        }
      }
    } catch (e: IOException) {
      // Better two windows than none.
      System.err.println("Cadence: can't tell whether it is already running: ${e.message}")
    }
    return true
  }

  override fun close() {
    server?.close() ?: return
    server = null
    Files.deleteIfExists(socket)
  }
}
