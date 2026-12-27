package eu.kanade.tachiyomi.network

import logcat.LogPriority
import okhttp3.Dns
import tachiyomi.core.common.util.system.logcat
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * Lets web pages use the DNS server from the settings, which WebView has no option for. Secure connections of a page
 * come here, inside the phone. The address is looked up with [dns], then the encrypted data passes through unread.
 */
internal class WebDnsProxy(private val dns: Dns) : Closeable {

    private val server = ServerSocket(0, BACKLOG, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))

    private val executor: ExecutorService = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "WebDnsProxy").apply { isDaemon = true }
    }

    val port: Int get() = server.localPort

    init {
        thread(isDaemon = true, name = "WebDnsProxy") {
            while (!server.isClosed) {
                try {
                    val client = server.accept()
                    executor.execute { serve(client) }
                } catch (e: IOException) {
                    if (!server.isClosed) logcat(LogPriority.WARN, e) { "Failed to accept a web page connection" }
                }
            }
        }
    }

    override fun close() {
        server.close()
        executor.shutdownNow()
    }

    private fun serve(client: Socket) {
        client.use {
            try {
                client.soTimeout = REQUEST_TIMEOUT
                val target = parseTarget(readHead(client.getInputStream()))
                if (target == null) {
                    client.reply("400 Bad Request")
                    return
                }
                val remote = try {
                    connect(target.first, target.second)
                } catch (e: IOException) {
                    logcat(LogPriority.INFO) { "Web page connection to ${target.first} failed: ${e.message}" }
                    client.reply("502 Bad Gateway")
                    return
                }
                remote.use {
                    client.soTimeout = 0
                    client.tcpNoDelay = true
                    client.reply("200 Connection Established")
                    val upload = executor.submit { pipe(client, remote) }
                    pipe(remote, client)
                    upload.get()
                }
            } catch (_: Exception) {
                // Either side left, which is how every connection ends
            }
        }
    }

    private fun connect(host: String, port: Int): Socket {
        // Phones often have IPv6 addresses without a working route, so the other kind goes first
        val addresses = dns.lookup(host)
            .filterNot { it.isLoopbackAddress || it.isAnyLocalAddress }
            .sortedBy { it !is Inet4Address }
        var failure: IOException? = null
        addresses.take(MAX_ADDRESSES).forEach { address ->
            val socket = Socket()
            try {
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(address, port), CONNECT_TIMEOUT)
                return socket
            } catch (e: IOException) {
                socket.close()
                failure = e
            }
        }
        throw failure ?: IOException("No usable address")
    }

    /** Copies until [from] ends, then tells [to] that nothing more comes. */
    private fun pipe(from: Socket, to: Socket) {
        try {
            val output = to.getOutputStream()
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val count = from.getInputStream().read(buffer)
                if (count < 0) break
                output.write(buffer, 0, count)
            }
            to.shutdownOutput()
        } catch (_: IOException) {
            // Wakes the copy in the other direction too
            from.close()
            to.close()
        }
    }

    private fun Socket.reply(status: String) {
        getOutputStream().write("HTTP/1.1 $status\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
    }

    companion object {
        private const val BACKLOG = 50
        private const val BUFFER_SIZE = 16 * 1024
        private const val CONNECT_TIMEOUT = 8_000
        private const val REQUEST_TIMEOUT = 15_000
        private const val MAX_ADDRESSES = 4
        private const val MAX_HEAD_SIZE = 16 * 1024

        /** Reads up to the empty line. Byte by byte, since what follows belongs to the page. */
        private fun readHead(input: InputStream): String {
            val head = StringBuilder()
            while (!head.endsWith("\r\n\r\n")) {
                val byte = input.read()
                if (byte < 0 || head.length >= MAX_HEAD_SIZE) throw IOException("Incomplete request")
                head.append(byte.toChar())
            }
            return head.toString()
        }

        /** Host and port of a "CONNECT host:port HTTP/1.1" request, or null for anything else. */
        internal fun parseTarget(head: String): Pair<String, Int>? {
            val parts = head.lineSequence().first().split(' ')
            if (parts.size != 3 || parts[0] != "CONNECT") return null
            val host = parts[1].substringBeforeLast(':', "").removeSurrounding("[", "]")
            val port = parts[1].substringAfterLast(':').toIntOrNull()?.takeIf { it in 1..65535 }
            if (host.isEmpty() || port == null) return null
            return host to port
        }
    }
}
