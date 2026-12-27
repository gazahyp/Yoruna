package eu.kanade.tachiyomi.ui.bookmark

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class PageBookmarkTest {

    private val first = PageBookmark(source = 1, mangaUrl = "/m", chapterUrl = "/c", page = 0)
    private val second = first.copy(page = 1)

    @Test
    fun `Adds the newest first and removes on the second tap`() {
        val both = emptyList<PageBookmark>().toggled(first).toggled(second)
        both shouldContainExactly listOf(second, first)
        // The time and names don't make it another page
        both.toggled(first.copy(title = "New", addedAt = 5)) shouldContainExactly listOf(second)
        both.isBookmarked(first.copy(addedAt = 9)) shouldBe true
        both.isBookmarked(first.copy(chapterUrl = "/d")) shouldBe false
    }
}
