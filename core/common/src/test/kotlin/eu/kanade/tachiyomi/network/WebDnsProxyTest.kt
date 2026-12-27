package eu.kanade.tachiyomi.network

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import okhttp3.Dns
import org.junit.jupiter.api.Test
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.UnknownHostException
import kotlin.concurrent.thread

class WebDnsProxyTest {

    @Test
    fun `Only a well formed CONNECT request has a target`() {
        WebDnsProxy.parseTarget("CONNECT example.com:443 HTTP/1.1\r\n\r\n") shouldBe ("example.com" to 443)
        WebDnsProxy.parseTarget("CONNECT [2606:4700::1111]:443 HTTP/1.1\r\n\r\n") shouldBe ("2606:4700::1111" to 443)
        WebDnsProxy.parseTarget("GET http://example.com/ HTTP/1.1\r\n\r\n").shouldBeNull()
        WebDnsProxy.parseTarget("CONNECT example.com HTTP/1.1\r\n\r\n").shouldBeNull()
        WebDnsProxy.parseTarget("CONNECT example.com:0 HTTP/1.1\r\n\r\n").shouldBeNull()
        WebDnsProxy.parseTarget("CONNECT :443 HTTP/1.1\r\n\r\n").shouldBeNull()
    }

    @Test
    fun `Data passes both ways to the address from the chosen DNS`() {
        val address = ownAddress() ?: return
        ServerSocket(0, 1, address).use { site ->
            thread(isDaemon = true) {
                site.accept().use { it.getOutputStream().write(it.getInputStream().readBytes().reversedArray()) }
            }
            withProxy({ listOf(address) }) { socket ->
                socket.ask("blocked.example", site.localPort) shouldStartWith "HTTP/1.1 200"
                socket.getOutputStream().write("hello".toByteArray())
                socket.shutdownOutput()
                socket.getInputStream().readBytes().decodeToString() shouldBe "olleh"
            }
        }
    }

    @Test
    fun `A name that is not found or points to the phone is refused`() {
        withProxy({ throw UnknownHostException(it) }) { it.ask("x.example", 443) shouldStartWith "HTTP/1.1 502" }
        withProxy({ listOf(InetAddress.getLoopbackAddress()) }) {
            it.ask("x.example", 443) shouldStartWith "HTTP/1.1 502"
        }
    }

    private fun withProxy(dns: Dns, block: (Socket) -> Unit) {
        WebDnsProxy(dns).use { proxy ->
            Socket("127.0.0.1", proxy.port).use {
                it.soTimeout = 10_000
                block(it)
            }
        }
    }

    private fun Socket.ask(host: String, port: Int): String {
        getOutputStream().write("CONNECT $host:$port HTTP/1.1\r\nHost: $host:$port\r\n\r\n".toByteArray())
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) head.append(getInputStream().read().toChar())
        return head.toString()
    }

    private fun ownAddress(): InetAddress? {
        return NetworkInterface.getNetworkInterfaces().asSequence()
            .filter { it.isUp }
            .flatMap { it.inetAddresses.asSequence() }
            .firstOrNull { it.isSiteLocalAddress }
    }
}
