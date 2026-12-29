package eu.kanade.tachiyomi.ui.social

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class SharedComicsTest {
    private val source = SharedComics.Source(7, "Sumber")

    @Test
    fun `A list comes back the same`() {
        val comics = List(12) { Triple("Judul $it", "/komik/$it", source) }
        val text = SharedComics.list("Favorit", "Gaza", comics).toQrText().shouldNotBeNull()
        val list = SharedComics.parse(" $text\n").shouldNotBeNull()
        list.isTaste shouldBe false
        list.name shouldBe "Favorit"
        list.owner shouldBe "Gaza"
        list.comics.map { it.title } shouldContainExactly comics.map { it.first }
        list.sourceOf(list.comics.first()) shouldBe source
    }

    @Test
    fun `A long list is too big for a QR code but not for a file`() {
        val comics = List(500) { Triple("Judul ${it * 7919}", "/komik/${it * 104729}", source) }
        val list = SharedComics.list("Semua", "", comics)
        list.toQrText().shouldBeNull()
        SharedComics.parse(list.toBytes()).shouldNotBeNull().comics.size shouldBe 500
    }

    @Test
    fun `A taste always fits in a QR code`() {
        val titles = List(900) { "Judul yang sangat panjang sekali nomor ${it * 7919} dan masih banyak lagi kata lain" }
        val taste = SharedComics.taste("Gaza", titles, listOf("Action", "Drama"))
        taste.toText().length shouldBeLessThanOrEqual 1000
        SharedComics.parse(taste.toText()).shouldNotBeNull().total shouldBe 900
    }

    @Test
    fun `Tastes are compared by title and genre`() {
        val taste = SharedComics.taste("Teman", listOf("Solo Leveling", "Blue Lock", "Berserk"), listOf("Action"))
        val same = taste.match(listOf("Komik Solo Leveling", "BLUE LOCK", "Berserk"), listOf("action"))
        same.percent shouldBe 100
        same.recommended shouldBe emptyList()

        val some = taste.match(listOf("Komik Solo Leveling", "A", "B", "C", "D", "E"), listOf("Action", "Romance"))
        some.shared shouldContainExactly listOf("Komik Solo Leveling")
        some.recommended shouldContainExactly listOf("Blue Lock", "Berserk")

        taste.match(emptyList(), emptyList()).percent shouldBe 0
    }

    @Test
    fun `Anything else is refused`() {
        SharedComics.parse("https://example.com").shouldBeNull()
        SharedComics.parse("yoruna:???").shouldBeNull()
        SharedComics.parse("yoruna:AAAA").shouldBeNull()
        SharedComics.parse(ByteArray(40) { it.toByte() }).shouldBeNull()
        val bomb = ByteArrayOutputStream()
        GZIPOutputStream(bomb).use { out -> repeat(7) { out.write(ByteArray(1024 * 1024)) } }
        SharedComics.parse(bomb.toByteArray()).shouldBeNull()
    }

    @Test
    fun `Hidden characters and broken entries are dropped`() {
        val list = SharedComics(
            name = "Daftar\u202E\u0000\nku",
            sources = listOf(source),
            comics = listOf(
                SharedComics.Comic("Baik\u200B", "/a", 0),
                SharedComics.Comic("Tanpa sumber", "/b", 5),
                SharedComics.Comic("", "/c", 0),
                SharedComics.Comic("Alamat rusak", "/d\n", 0),
            ),
        )
        val clean = SharedComics.parse(list.toText()).shouldNotBeNull()
        clean.name shouldBe "Daftar ku"
        clean.comics.map { it.title } shouldContainExactly listOf("Baik")
    }
}
