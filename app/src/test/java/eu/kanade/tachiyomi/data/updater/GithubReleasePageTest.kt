package eu.kanade.tachiyomi.data.updater

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.data.release.GithubReleasePage

class GithubReleasePageTest {

    @Test
    fun `The tag is read from the address`() {
        GithubReleasePage.tag("https://github.com/a/b/releases/tag/v1.6.0") shouldBe "v1.6.0"
        GithubReleasePage.tag("https://github.com/a/b/releases") shouldBe null
    }

    @Test
    fun `Only files of the release are listed`() {
        val html = """
            <a href="/a/b/releases/download/v1.6.0/Yoruna-arm64-v8a.apk" rel="nofollow">x</a>
            <a href="/a/b/archive/refs/tags/v1.6.0.zip">x</a>
        """.trimIndent()

        GithubReleasePage.assets(html, "a/b").map { it.name to it.downloadLink } shouldBe listOf(
            "Yoruna-arm64-v8a.apk" to "https://github.com/a/b/releases/download/v1.6.0/Yoruna-arm64-v8a.apk",
        )
    }

    @Test
    fun `The notes of the right version become Markdown`() {
        val feed = """
            <feed><title>x</title>
            <entry><link href="https://github.com/a/b/releases/tag/v1.6.0"/><content type="html">&lt;h1&gt;Judul&lt;/h1&gt;
            &lt;h2&gt;NEW&lt;/h2&gt;
            &lt;ul&gt;
            &lt;li&gt;Satu&lt;/li&gt;
            &lt;li&gt;Menu &amp;gt; &lt;b&gt;Dua&lt;/b&gt;&lt;/li&gt;
            &lt;/ul&gt;</content></entry>
            <entry><link href="https://github.com/a/b/releases/tag/v1.5.0"/><content type="html">Lama</content></entry>
            </feed>
        """.trimIndent()

        GithubReleasePage.notes(feed, "v1.6.0").lines().filter { it.isNotEmpty() } shouldBe
            listOf("# Judul", "## NEW", "- Satu", "- Menu > Dua")
        GithubReleasePage.notes(feed, "v1.5.0") shouldBe "Lama"
        GithubReleasePage.notes(feed, "v1.0.0") shouldBe ""
    }
}
