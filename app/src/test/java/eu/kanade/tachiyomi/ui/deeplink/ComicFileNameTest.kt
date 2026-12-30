package eu.kanade.tachiyomi.ui.deeplink

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ComicFileNameTest {

    private fun comicOf(displayName: String) = ComicFileName.of(displayName, null)?.comic

    @Test
    fun `the chapters of a comic get the same title`() {
        comicOf("Solo Leveling Chapter 12.cbz") shouldBe "Solo Leveling"
        comicOf("Solo Leveling 13.cbz") shouldBe "Solo Leveling"
        comicOf("Solo_Leveling_-_Ch._14.5.CBZ") shouldBe "Solo Leveling"
        comicOf("Solo Leveling bab 15 - Ruang Bos.zip") shouldBe "Solo Leveling"
        comicOf("[Grup] Solo Leveling 16 (Digital) [HD].cbr") shouldBe "Solo Leveling"
    }

    @Test
    fun `volume and chapter are both left out`() {
        comicOf("Berserk v01 c003.cbz") shouldBe "Berserk"
        comicOf("Berserk Vol. 3 Ch. 12.pdf") shouldBe "Berserk"
    }

    @Test
    fun `numbers that belong to the title stay`() {
        comicOf("20th Century Boys 4.cbz") shouldBe "20th Century Boys"
        comicOf("DOC-20261230-WA0012.pdf") shouldBe "DOC-20261230-WA0012"
        comicOf("2026.pdf") shouldBe "2026"
    }

    @Test
    fun `a file that is only named after its chapter keeps the name`() {
        comicOf("Chapter 12.cbz") shouldBe "Chapter 12"
    }

    @Test
    fun `the chapter keeps the whole name`() {
        ComicFileName.of("Solo Leveling Chapter 12.cbz", null) shouldBe
            ComicFileName(comic = "Solo Leveling", chapter = "Solo Leveling Chapter 12", extension = "cbz")
    }

    @Test
    fun `the type of the file helps when the name has no extension`() {
        ComicFileName.of("Berserk Vol. 3", "application/pdf") shouldBe
            ComicFileName(comic = "Berserk", chapter = "Berserk Vol. 3", extension = "pdf")
    }

    @Test
    fun `other files are not comics`() {
        ComicFileName.of("tugas.docx", "application/octet-stream") shouldBe null
        ComicFileName.of("foto", null) shouldBe null
    }
}
