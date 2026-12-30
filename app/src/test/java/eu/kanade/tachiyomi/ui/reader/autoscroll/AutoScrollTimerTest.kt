package eu.kanade.tachiyomi.ui.reader.autoscroll

import eu.kanade.tachiyomi.ui.reader.model.ChapterTransition
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter

class AutoScrollTimerTest {

    private val chapters = (1L..4L).map { number ->
        ReaderChapter(Chapter.create().copy(id = number, url = "/$number"))
    }

    private val timer = AutoScrollTimer.EndOfChapter(chapterId = 2L, later = setOf(3L, 4L))

    private fun page(number: Int) = ReaderPage(0).apply { chapter = chapters[number - 1] }

    @Test
    fun `Minutes run out`() {
        val after = AutoScrollTimer.After(minutes = 15, end = 900_000)
        after.isDue(null, 899_999) shouldBe false
        after.isDue(null, 900_000) shouldBe true
        after.minutesLeft(0) shouldBe 15
        after.minutesLeft(840_001) shouldBe 1
    }

    @Test
    fun `The chapter itself and the ones before it don't stop the scroll`() {
        timer.isDue(page(2), 0) shouldBe false
        timer.isDue(page(1), 0) shouldBe false
        timer.isDue(ChapterTransition.Prev(chapters[1], chapters[0]), 0) shouldBe false
        timer.isDue(ChapterTransition.Next(chapters[0], chapters[1]), 0) shouldBe false
        timer.isDue(null, 0) shouldBe false
    }

    @Test
    fun `The end of the chapter and everything later stop it`() {
        timer.isDue(ChapterTransition.Next(chapters[1], chapters[2]), 0) shouldBe true
        timer.isDue(ChapterTransition.Next(chapters[1], null), 0) shouldBe true
        timer.isDue(ChapterTransition.Prev(chapters[2], chapters[1]), 0) shouldBe true
        timer.isDue(page(3), 0) shouldBe true
        timer.isDue(page(4), 0) shouldBe true
    }
}
