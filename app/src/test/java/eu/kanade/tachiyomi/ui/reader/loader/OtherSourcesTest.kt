package eu.kanade.tachiyomi.ui.reader.loader

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter

class OtherSourcesTest {

    private fun chapter(url: String, number: Double, name: String = "Chapter $number", scanlator: String? = null) =
        Chapter.create().copy(url = url, chapterNumber = number, name = name, scanlator = scanlator)

    @Test
    fun `Searches for the title first, then for the start of its longest part`() {
        OtherSources.queries("Solo Leveling") shouldContainExactly listOf("Solo Leveling")
        OtherSources.queries("Re:Zero kara Hajimeru Isekai Seikatsu Dai Yon Shou") shouldContainExactly listOf(
            "Re:Zero kara Hajimeru Isekai Seikatsu Dai Yon Shou",
            "Zero kara Hajimeru Isekai Seikatsu",
        )
    }

    @Test
    fun `A title of signs only is still searched for`() {
        OtherSources.queries("???").size shouldBe 1
    }

    @Test
    fun `Picks the chapter with the same number, never one that is only close`() {
        val chapters = listOf(chapter("a", 11.0), chapter("b", 10.5), chapter("c", 10.0))

        OtherSources.pick(chapter("x", 10.5), chapters)?.url shouldBe "b"
        OtherSources.pick(chapter("x", 10.4), chapters) shouldBe null
        OtherSources.pick(chapter("x", 12.0), chapters) shouldBe null
    }

    @Test
    fun `Prefers the same group when there are several versions of a chapter`() {
        val chapters = listOf(
            chapter("a", 3.0, scanlator = "One"),
            chapter("b", 3.0, scanlator = "Two"),
        )

        OtherSources.pick(chapter("x", 3.0, scanlator = "Two"), chapters)?.url shouldBe "b"
        OtherSources.pick(chapter("x", 3.0, scanlator = "Three"), chapters)?.url shouldBe "a"
        OtherSources.pick(chapter("x", 3.0), chapters)?.url shouldBe "a"
    }

    @Test
    fun `A chapter without a number is found by its name`() {
        val chapters = listOf(chapter("a", -1.0, "Oneshot"), chapter("b", -1.0, "Side story: Summer!"))

        OtherSources.pick(chapter("x", -1.0, "side story - summer"), chapters)?.url shouldBe "b"
        OtherSources.pick(chapter("x", -1.0, "Epilogue"), chapters) shouldBe null
        OtherSources.pick(chapter("x", -1.0, "???"), chapters) shouldBe null
    }
}
