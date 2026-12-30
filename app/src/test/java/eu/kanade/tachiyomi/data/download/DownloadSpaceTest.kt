package eu.kanade.tachiyomi.data.download

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class DownloadSpaceTest {

    private val now = Instant.parse("2026-12-30T12:00:00Z")

    private fun chapter(id: Long, readAt: Instant?, order: Long = 0) =
        ReadChapter(Manga.create(), Chapter.create().copy(id = id, sourceOrder = order), readAt)

    private fun order(vararg chapters: ReadChapter) = chapters.asList().inDeleteOrder(now).map { it.chapter.id }

    @Test
    fun `Deletes what was read longest ago first`() {
        order(chapter(1, now - 3.days), chapter(2, now - 9.days), chapter(3, now - 5.days)) shouldBe listOf(2L, 3L, 1L)
    }

    @Test
    fun `Keeps what was read within the last day`() {
        order(chapter(1, now - 23.hours), chapter(2, now - 25.hours)) shouldBe listOf(2L)
    }

    @Test
    fun `Starts with the first chapters when they were only marked as read`() {
        // The latest chapter has the lowest number
        order(chapter(1, now - 9.days), chapter(2, null, order = 0), chapter(3, null, order = 7)) shouldBe
            listOf(3L, 2L, 1L)
    }
}
