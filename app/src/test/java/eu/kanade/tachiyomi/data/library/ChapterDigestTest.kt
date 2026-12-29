package eu.kanade.tachiyomi.data.library

import eu.kanade.tachiyomi.data.library.ChapterDigest.Companion.plusCounts
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.Manga
import java.time.Duration
import java.time.LocalDateTime

class ChapterDigestTest {

    @Test
    fun `The chapters of several updates add up`() {
        mapOf(1L to 2, 2L to 1).plusCounts(mapOf(2L to 3, 3L to 1)) shouldBe mapOf(1L to 2, 2L to 4, 3L to 1)
    }

    @Test
    fun `Comes today, or tomorrow when the hour is over`() {
        val now = LocalDateTime.of(2026, 12, 31, 18, 30)
        ChapterDigest.untilHour(19, now) shouldBe Duration.ofMinutes(30)
        ChapterDigest.untilHour(18, now) shouldBe Duration.ofMinutes(23 * 60 + 30)
    }

    @Test
    fun `Leaves out what was read in the meantime`() {
        fun item(id: Long, unread: Long) = LibraryManga(
            manga = Manga.create().copy(id = id),
            categories = emptyList(),
            totalChapters = 10,
            readCount = 10 - unread,
            bookmarkCount = 0,
            latestUpload = null,
            chapterFetchedAt = null,
            lastRead = null,
        )
        val library = listOf(item(1, unread = 1), item(2, unread = 0), item(3, unread = 9), item(4, unread = 5))
        ChapterDigest.stillNew(mapOf(1L to 3, 2L to 2, 3L to 4), library).map { it.first.id to it.second }
            .shouldContainExactly(3L to 4, 1L to 1)
    }
}
