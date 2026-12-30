package eu.kanade.presentation.components

import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ChipRowTest {

    @Test
    fun `chips share the row evenly`() {
        chipWidths(listOf(52, 57, 61, 49), maxWidth = 300, gap = 8) shouldBe listOf(listOf(69, 69, 69, 69))
    }

    @Test
    fun `a long text gets the room that the others do not need`() {
        val row = chipWidths(listOf(90, 60, 60, 50), maxWidth = 300, gap = 8).single()
        row shouldBe listOf(94, 64, 64, 54)
        row.sum() + 3 * 8 shouldBe 300
    }

    @Test
    fun `chips that do not fit go on below in even rows`() {
        chipWidths(listOf(80, 80, 85, 75), maxWidth = 300, gap = 8) shouldBe listOf(listOf(146, 146), listOf(146, 146))
        chipWidths(listOf(200, 200, 200), maxWidth = 300, gap = 8) shouldBe List(3) { listOf(300) }
    }

    @Test
    fun `no chip is ever wider than the row`() {
        chipWidths(listOf(400, 20), maxWidth = 300, gap = 8).flatten().forEach { it shouldBeLessThanOrEqual 300 }
        chipWidths(emptyList(), maxWidth = 300, gap = 8) shouldBe emptyList()
    }
}
