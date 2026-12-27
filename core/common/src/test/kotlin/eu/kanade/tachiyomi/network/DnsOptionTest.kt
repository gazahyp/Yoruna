package eu.kanade.tachiyomi.network

import io.kotest.matchers.collections.shouldBeUnique
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Test

class DnsOptionTest {

    @Test
    fun `Every option has its own id and usable addresses`() {
        val ids = DnsOption.entries.map { it.id } + DnsOption.SYSTEM_ID + DnsOption.CUSTOM_ID
        ids.shouldBeUnique()
        DnsOption.entries.forEach {
            it.createDns(OkHttpClient())
            DnsOption.fromId(it.id) shouldBe it
        }
        DnsOption.fromId(DnsOption.SYSTEM_ID).shouldBeNull()
    }

    @Test
    fun `Own server needs a secure address`() {
        DnsOption.parseCustomUrl(" https://dns.nextdns.io/abc ")?.host shouldBe "dns.nextdns.io"
        DnsOption.parseCustomUrl("http://dns.example").shouldBeNull()
        DnsOption.parseCustomUrl("1.1.1.1").shouldBeNull()
        DnsOption.parseCustomUrl("").shouldBeNull()
    }
}
