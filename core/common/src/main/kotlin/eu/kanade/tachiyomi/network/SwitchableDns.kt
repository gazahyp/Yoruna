package eu.kanade.tachiyomi.network

import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

/**
 * Asks the DNS server picked in the settings. The choice is read on every lookup, so a change works right away.
 *
 * @param client used to reach the DNS server itself.
 */
class SwitchableDns(
    private val preferences: NetworkPreferences,
    client: OkHttpClient,
) : Dns {
    // An answer is needed before anything loads, so a dead server should fail soon
    private val client = client.newBuilder().callTimeout(LOOKUP_TIMEOUT).build()

    @Volatile
    private var current: Pair<Selection, Dns>? = null

    override fun lookup(hostname: String): List<InetAddress> {
        val selection = Selection(preferences.dohProvider.get(), preferences.customDnsUrl.get())
        val dns = current?.takeIf { it.first == selection }?.second
            ?: createDns(selection.id, selection.customUrl).also { current = selection to it }
        return dns.lookup(hostname)
    }

    /** Asks the server once to connect, then returns how long the next answer takes. Throws when it can't be used. */
    fun measure(id: Int): Duration {
        val dns = createDns(id, preferences.customDnsUrl.get())
        dns.lookup(TEST_HOSTS.first())
        return measureTime { dns.lookup(TEST_HOSTS.last()) }
    }

    private fun createDns(id: Int, customUrl: String): Dns {
        if (id == DnsOption.CUSTOM_ID) {
            val url = DnsOption.parseCustomUrl(customUrl) ?: return Dns.SYSTEM
            return DnsOverHttps.Builder().client(client).url(url).build()
        }
        return DnsOption.fromId(id)?.createDns(client) ?: Dns.SYSTEM
    }

    private data class Selection(val id: Int, val customUrl: String)

    private companion object {
        val LOOKUP_TIMEOUT = 10.seconds
        val TEST_HOSTS = listOf("example.com", "example.org")
    }
}
