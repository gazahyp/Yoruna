package eu.kanade.tachiyomi.data.library

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class LibraryUpdateScheduleTest {

    private val hour = 3_600_000L

    @Test
    fun `Is overdue after the interval, and when it never ran`() {
        LibraryUpdateWorker.isOverdue(last = 100 * hour, intervalHours = 6, now = 105 * hour) shouldBe false
        LibraryUpdateWorker.isOverdue(last = 100 * hour, intervalHours = 6, now = 107 * hour) shouldBe true
        LibraryUpdateWorker.isOverdue(last = 0, intervalHours = 6, now = 100 * hour) shouldBe true
    }

    @Test
    fun `Is never overdue when the user turned it off`() {
        LibraryUpdateWorker.isOverdue(last = 0, intervalHours = 0, now = 100 * hour) shouldBe false
    }

    @Test
    fun `A clock that was wrong does not stop the updates`() {
        LibraryUpdateWorker.isOverdue(last = 900 * hour, intervalHours = 6, now = 100 * hour) shouldBe true
    }

    @Test
    fun `Starts with what the update before did not reach`() {
        LibraryUpdateWorker.uncheckedFirst(listOf(1L, 2L, 3L, 4L), setOf("1", "3")) { it }
            .shouldContainExactly(2L, 4L, 1L, 3L)
    }

    @Test
    fun `Starts over once every entry had its turn`() {
        val all = listOf("1", "2", "3")
        LibraryUpdateWorker.rememberChecked(setOf("1"), setOf("2"), all) shouldBe setOf("1", "2")
        LibraryUpdateWorker.rememberChecked(setOf("1", "2"), setOf("3", "1"), all) shouldBe setOf("3", "1")
    }
}
