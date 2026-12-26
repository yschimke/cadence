package ee.schimke.cadence.desktop

import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.FileChannel
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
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
  fun claim(): Boolean = oneAtATime(::claimSocket)

  private fun claimSocket(): Boolean {
    val address = UnixDomainSocketAddress.of(socket)
    try {
      SocketChannel.open(address).close()
      return false
    } catch (_: IOException) {
      // Nobody is listening: any socket file is left from a crash.
    }
    try {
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
    val channel = server ?: return
    server = null
    oneAtATime {
      channel.close()
      Files.deleteIfExists(socket)
    }
  }

  /**
   * Holds a lock file against other Cadences starting or closing at the same moment, which could
   * otherwise delete a socket that has just come into use.
   */
  private fun <T> oneAtATime(block: () -> T): T {
    val lock =
      try {
        Files.createDirectories(socket.parent)
        FileChannel.open(socket.resolveSibling("${socket.fileName}.lock"), CREATE, WRITE).also {
          it.lock()
        }
      } catch (e: IOException) {
        System.err.println("Cadence: can't lock its folder: ${e.message}")
        null
      }
    return lock.use { block() }
  }
}
