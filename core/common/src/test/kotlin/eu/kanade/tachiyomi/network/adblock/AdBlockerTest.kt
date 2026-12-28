package eu.kanade.tachiyomi.network.adblock

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class AdBlockerTest {

    @Test
    fun `finds the type of a request`() {
        fun kinds(url: String, vararg headers: Pair<String, String>) = requestKinds(url, mapOf(*headers))

        kinds("https://a.example/x", "Accept" to "text/html,application/xhtml+xml") shouldBe "subdocument"
        kinds("https://a.example/x", "accept" to "image/avif,image/webp,*/*;q=0.8") shouldBe "image"
        kinds("https://a.example/x", "Accept" to "text/css,*/*;q=0.1") shouldBe "stylesheet"
        kinds("https://a.example/a.min.JS?v=1.png", "Accept" to "*/*") shouldBe "script"
        kinds("https://a.example/01.webp#top", "Accept" to "*/*") shouldBe "image"
        kinds("https://a.example/video", "Accept" to "*/*", "range" to "bytes=0-") shouldBe "media"
        kinds("https://a.example/api/v1.2/tag", "Accept" to "*/*") shouldBe "script,xhr"
        kinds("https://a.example") shouldBe "script,xhr"
        kinds("") shouldBe "script,xhr"
    }

    @Test
    fun `knows sign in pages`() {
        isSignIn("https://accounts.google.com/o/oauth2/v2/auth?client_id=1") shouldBe true
        isSignIn("https://www.facebook.com/dialog/share") shouldBe true
        isSignIn("https://id.example/oauth/authorize?x=1") shouldBe true
        isSignIn("http://accounts.google.com/") shouldBe false
        isSignIn("https://notfacebook.com/") shouldBe false
        isSignIn("https://ads.example/?next=oauth") shouldBe false
        isSignIn("about:blank") shouldBe false
    }

    @Test
    fun `keeps one entry for a site`() {
        siteOf("https://www.Comic.example/chapter/1") shouldBe "comic.example"
        siteOf("https://m.comic.example") shouldBe "m.comic.example"
        siteOf("about:blank") shouldBe null
    }

    @Test
    fun `refuses pages in place of a filter list`(@TempDir folder: File) {
        val file = File(folder, "list.txt")
        val rules = "||ads.example^\n".repeat(1_000)
        file.writeText("[Adblock Plus 2.0]\n$rules")
        looksLikeFilterList(file) shouldBe true
        file.writeText("\uFEFF! Title: list\n$rules")
        looksLikeFilterList(file) shouldBe true
        file.writeText("<!DOCTYPE html>\n$rules")
        looksLikeFilterList(file) shouldBe false
        file.writeText("[Adblock Plus 2.0]\n")
        looksLikeFilterList(file) shouldBe false
    }
}
