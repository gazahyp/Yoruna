package eu.kanade.tachiyomi.network

import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress

/**
 * DNS servers the user can pick, all reached over HTTPS. [id] is what gets saved, so it must never change.
 * [addresses] are the servers' own addresses, so finding them doesn't need the DNS that is being replaced.
 */
enum class DnsOption(
    val id: Int,
    val label: String,
    val group: Group,
    private val url: String,
    private vararg val addresses: String,
) {
    CLOUDFLARE(
        1,
        "Cloudflare",
        Group.GENERAL,
        "https://cloudflare-dns.com/dns-query",
        "1.1.1.1",
        "1.0.0.1",
        "162.159.36.1",
        "162.159.46.1",
        "2606:4700:4700::1111",
        "2606:4700:4700::1001",
    ),
    GOOGLE(
        2,
        "Google",
        Group.GENERAL,
        "https://dns.google/dns-query",
        "8.8.8.8",
        "8.8.4.4",
        "2001:4860:4860::8888",
        "2001:4860:4860::8844",
    ),
    QUAD9(
        4,
        "Quad9",
        Group.GENERAL,
        "https://dns.quad9.net/dns-query",
        "9.9.9.9",
        "149.112.112.112",
        "2620:fe::fe",
        "2620:fe::9",
    ),
    ADGUARD_UNFILTERED(
        3,
        "AdGuard",
        Group.GENERAL,
        "https://dns-unfiltered.adguard.com/dns-query",
        "94.140.14.140",
        "94.140.14.141",
        "2a10:50c0::1:ff",
        "2a10:50c0::2:ff",
    ),
    OPENDNS(
        13,
        "OpenDNS",
        Group.GENERAL,
        "https://doh.opendns.com/dns-query",
        "146.112.41.2",
    ),
    DNS_SB(
        14,
        "DNS.SB",
        Group.GENERAL,
        "https://doh.dns.sb/dns-query",
        "185.222.222.222",
        "45.11.45.11",
    ),
    CONTROL_D(
        10,
        "Control D",
        Group.GENERAL,
        "https://freedns.controld.com/p0",
        "76.76.2.11",
        "76.76.2.0",
        "76.76.10.0",
    ),
    MULLVAD(
        9,
        "Mullvad",
        Group.GENERAL,
        "https://dns.mullvad.net/dns-query",
        "194.242.2.2",
        "2a07:e340::2",
    ),
    NJALLA(
        11,
        "Njalla",
        Group.GENERAL,
        "https://dns.njal.la/dns-query",
        "95.215.19.53",
        "2001:67c:2354:2::53",
    ),
    ADGUARD_ADS(
        15,
        "AdGuard",
        Group.AD_BLOCKING,
        "https://dns.adguard-dns.com/dns-query",
        "94.140.14.14",
        "94.140.15.15",
        "2a10:50c0::ad1:ff",
        "2a10:50c0::ad2:ff",
    ),
    CONTROL_D_ADS(
        16,
        "Control D",
        Group.AD_BLOCKING,
        "https://freedns.controld.com/p2",
        "76.76.2.11",
        "76.76.2.2",
        "76.76.10.2",
    ),
    MULLVAD_ADS(
        17,
        "Mullvad",
        Group.AD_BLOCKING,
        "https://adblock.dns.mullvad.net/dns-query",
        "194.242.2.3",
        "2a07:e340::3",
    ),
    CLOUDFLARE_SECURITY(
        18,
        "Cloudflare Security",
        Group.MALWARE_BLOCKING,
        "https://security.cloudflare-dns.com/dns-query",
        "1.1.1.2",
        "1.0.0.2",
        "2606:4700:4700::1112",
        "2606:4700:4700::1002",
    ),
    ALIDNS(
        5,
        "AliDNS",
        Group.ASIA,
        "https://dns.alidns.com/dns-query",
        "223.5.5.5",
        "223.6.6.6",
        "2400:3200::1",
        "2400:3200:baba::1",
    ),
    DNSPOD(
        6,
        "DNSPod",
        Group.ASIA,
        "https://doh.pub/dns-query",
        "1.12.12.12",
        "120.53.53.53",
    ),
    QUAD101(
        8,
        "Quad 101",
        Group.ASIA,
        "https://dns.twnic.tw/dns-query",
        "101.101.101.101",
        "2001:de4::101",
        "2001:de4::102",
    ),
    SHECAN(
        12,
        "Shecan",
        Group.ASIA,
        "https://free.shecan.ir/dns-query",
        "178.22.122.100",
        "185.51.200.2",
    ),
    ;

    enum class Group {
        GENERAL,
        AD_BLOCKING,
        MALWARE_BLOCKING,
        ASIA,
    }

    internal fun createDns(client: OkHttpClient): Dns {
        return DnsOverHttps.Builder()
            .client(client)
            .url(url.toHttpUrl())
            .bootstrapDnsHosts(addresses.map(InetAddress::getByName))
            .build()
    }

    companion object {
        /** The DNS of the phone or network. */
        const val SYSTEM_ID = -1

        /** The address the user typed. */
        const val CUSTOM_ID = 100

        fun fromId(id: Int): DnsOption? = entries.find { it.id == id }

        /** Returns the server address in [text], or null when it can't be one. */
        fun parseCustomUrl(text: String): HttpUrl? {
            return text.trim().toHttpUrlOrNull()?.takeIf { it.isHttps }
        }
    }
}
