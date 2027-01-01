package eu.kanade.tachiyomi.source.website

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.junit.jupiter.api.Test

class WebsiteParserTest {

    private fun page(html: String, url: String = "https://site.test/manga/"): Document = Jsoup.parse(html, url)

    @Test
    fun `Finds covers that link to titles`() {
        val document = page(
            """
            <header><a href="/"><img src="/logo.png" alt="Site"></a></header>
            <div class="item"><a href="/manga/moon-king/"><img data-src="/c/moon.jpg" src="data:image/gif;base64,x"></a>
              <h3><a href="/manga/moon-king/">Moon King</a></h3>
              <a href="/manga/moon-king/chapter-9/">Chapter 9</a></div>
            <div class="item"><a href="https://www.site.test/manga/sun/" title="Sun"><img src="/c/sun.jpg"></a></div>
            <a href="/genre/action/"><img src="/c/action.jpg" alt="Action"></a>
            <a href="https://ads.test/x"><img src="/c/ad.jpg" alt="Win a prize"></a>
            <a href="/manga/moon-king/chapter-9/"><img src="/c/thumb.jpg" alt="Moon King Chapter 9"></a>
            """,
        )

        WebsiteParser.titles(document) shouldContainExactly listOf(
            WebsiteParser.Title("/manga/moon-king/", "Moon King", "https://site.test/c/moon.jpg"),
            WebsiteParser.Title("/manga/sun/", "Sun", "https://site.test/c/sun.jpg"),
        )
    }

    @Test
    fun `Lists chapters of this title with the newest first`() {
        val document = page(
            """
            <a href="/moon-king-chapter-1/">Read first</a>
            <ul>
              <li><a href="/moon-king-chapter-1/">Chapter 1</a></li>
              <li><a href="/moon-king-chapter-2/">Chapter 2</a></li>
              <li><a href="/moon-king-chapter-10/">Chapter 10: End</a></li>
            </ul>
            <div><a href="/sun-chapter-4/">Sun Chapter 4</a></div>
            """,
            "https://site.test/manga/moon-king/",
        )

        WebsiteParser.chapters(document) shouldContainExactly listOf(
            WebsiteParser.Chapter("/moon-king-chapter-10/", "Chapter 10: End"),
            WebsiteParser.Chapter("/moon-king-chapter-2/", "Chapter 2"),
            WebsiteParser.Chapter("/moon-king-chapter-1/", "Chapter 1"),
        )
    }

    @Test
    fun `Understands Indonesian chapters and keeps newest first`() {
        val document = page(
            """<a href="/baca/12">Bab 12</a><a href="/baca/11.5">Bab 11.5</a><a href="/baca/11">Bab 11</a>
            <a href="/chat">Chat 24 jam</a>""",
            "https://site.test/komik/x",
        )

        WebsiteParser.chapters(document).map { it.name } shouldContainExactly listOf("Bab 12", "Bab 11.5", "Bab 11")
    }

    @Test
    fun `Reads pages in order without ads and related titles`() {
        val document = page(
            """
            <div class="reader">
              <p><img src="/p/1.jpg"></p><p><img data-src=" /p/2.jpg " src="/loading.gif"></p><p><img src="/p/3.jpg"></p>
              <a href="https://ads.test"><img src="/p/ad.jpg"></a>
            </div>
            <div class="related">
              <a href="/manga/a/"><img src="/c/a.jpg"></a><a href="/manga/b/"><img src="/c/b.jpg"></a>
              <a href="/manga/c/"><img src="/c/c.jpg"></a><a href="/manga/d/"><img src="/c/d.jpg"></a>
            </div>
            <img src="/p/tiny.jpg" width="40">
            """,
        )

        WebsiteParser.pages(document) shouldContainExactly
            listOf("https://site.test/p/1.jpg", "https://site.test/p/2.jpg", "https://site.test/p/3.jpg")
    }

    @Test
    fun `Reads pages from a script`() {
        val document = page(
            """<div><img src="/one.jpg"></div>
            <script>reader({"images":["https:\/\/img.test\/1.webp","https:\/\/img.test\/2.webp"]})</script>""",
        )

        WebsiteParser.pages(document) shouldContainExactly
            listOf("https://img.test/1.webp", "https://img.test/2.webp")
    }

    @Test
    fun `Reads the single image of a strip that links to the next one`() {
        val document = page("""<div><a href="/strip/3"><img src="/strips/2.png"></a></div>""")

        WebsiteParser.pages(document) shouldContainExactly listOf("https://site.test/strips/2.png")
    }

    @Test
    fun `Leaves covers out of the pages in a script`() {
        val document = page(
            """<script>reader(["https://img.test/site/logo2.png","https://img.test/p/1.webp","https://img.test/p/2.webp",
            "https://img.test/p/3.webp"])</script>""",
        )

        WebsiteParser.pages(document) shouldContainExactly
            listOf("https://img.test/p/1.webp", "https://img.test/p/2.webp", "https://img.test/p/3.webp")
    }

    @Test
    fun `Names a title by its label and a chapter without its date`() {
        val list = page(
            """<a class="titleItem" href="/a"><div>UP</div><img src="/a.jpg"><div>Action</div>
            <strong class="title">Moon King</strong><div>64K</div></a>""",
        )
        val title = page(
            """<a href="/a/chapter-2">Chapter 2 02/05/2026</a><a href="/a/chapter-1">Chapter 1 3 days ago</a>""",
        )

        WebsiteParser.titles(list).map { it.name } shouldContainExactly listOf("Moon King")
        WebsiteParser.chapters(title).map { it.name } shouldContainExactly listOf("Chapter 2", "Chapter 1")
    }

    @Test
    fun `Follows a front page to where the titles are`() {
        fun links(host: String) = (1..3).joinToString("") {
            """<a href="https://$host/manga/$it/"><img src="/$it.jpg"><h3>Title $it</h3></a>"""
        }
        val url = "https://mysite.test/"

        WebsiteParser.portalTarget(page(links("v8.mysite.example"), url)) shouldBe "https://v8.mysite.example/"
        WebsiteParser.portalTarget(page(links("ads.example"), url)).shouldBeNull()
        WebsiteParser.portalTarget(page(links("mysite.test"), url)).shouldBeNull()
    }

    @Test
    fun `Finds the best icon of a site`() {
        val document = page(
            """<link rel="shortcut icon" href="/favicon.ico"><link rel="icon" href="/icon.svg" sizes="any">
            <link rel="icon" href="/32.png" sizes="32x32"><link rel="apple-touch-icon" href="/apple.png">
            <link rel="stylesheet" href="/icon.css">""",
        )

        WebsiteParser.icons(document) shouldContainExactly
            listOf("https://site.test/apple.png", "https://site.test/32.png", "https://site.test/favicon.ico")
    }

    @Test
    fun `Finds the next list page and the search box`() {
        val document = page(
            """<form action="/"><input type="hidden" name="type" value="manga"><input name="s"></form>
            <a class="next" href="/manga/page/2/">Next</a>""",
        )

        WebsiteParser.nextPage(document) shouldBe "https://site.test/manga/page/2/"
        WebsiteParser.searchUrl(document, "moon king") shouldBe "https://site.test/?type=manga&s=moon%20king"
    }

    @Test
    fun `Finds nothing in a page without comics`() {
        val document = page("<p>Hello</p><a href='/about'>About</a>")

        WebsiteParser.titles(document).shouldBeEmpty()
        WebsiteParser.chapters(document).shouldBeEmpty()
        WebsiteParser.pages(document).shouldBeEmpty()
        WebsiteParser.nextPage(document).shouldBeNull()
        WebsiteParser.searchUrl(document, "x").shouldBeNull()
    }

    @Test
    fun `Accepts addresses the way people type them`() {
        Website.parseUrl(" example.com/list ")?.toString() shouldBe "https://example.com/list"
        Website.parseUrl("example. com /list")?.toString() shouldBe "https://example.com/list"
        Website.parseUrl("Baca di sini: https://example.com/list ya")?.toString() shouldBe "https://example.com/list"
        Website.parseUrl("http://10.0.2.2:8080")?.toString() shouldBe "http://10.0.2.2:8080/"
        Website.parseUrl("example").shouldBeNull()
        Website.parseUrl("two words.com").shouldBeNull()
        Website.parseUrl("ftp://example.com").shouldBeNull()
        Website.parseUrl("").shouldBeNull()
    }

    @Test
    fun `Gives a site a stable id and a name`() {
        val url = Website.parseUrl("https://www.example.com/a")!!
        val website = Website.create("", url)

        website.name shouldBe "example.com"
        website.id shouldBe Website.create("Other", url).id
        (website.id > 0) shouldBe true
    }
}
