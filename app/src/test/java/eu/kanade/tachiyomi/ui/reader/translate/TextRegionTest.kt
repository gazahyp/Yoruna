package eu.kanade.tachiyomi.ui.reader.translate

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class TextRegionTest {

    @Test
    fun `Blocks in one bubble are one sentence and other bubbles stay apart`() {
        val regions = listOf(
            TextRegion(100, 130, 200, 150, "YOU GO?", 20),
            TextRegion(100, 100, 200, 120, "WHERE DID", 20),
            TextRegion(500, 100, 600, 120, "HOME", 20),
        )
        val merged = TextRegion.merge(regions, isRightToLeft = false)
        merged shouldHaveSize 2
        merged.first { it.left == 100 } shouldBe TextRegion(100, 100, 200, 150, "WHERE DID YOU GO?", 20)
    }

    @Test
    fun `A block that touches two groups joins them`() {
        val regions = listOf(
            TextRegion(0, 0, 100, 20, "a", 20),
            TextRegion(0, 60, 100, 80, "c", 20),
            TextRegion(0, 30, 100, 50, "b", 20),
        )
        TextRegion.merge(regions, isRightToLeft = false).single().text shouldBe "a b c"
    }

    @Test
    fun `A large sound effect does not join the small text next to it`() {
        val regions = listOf(TextRegion(0, 0, 100, 20, "small", 20), TextRegion(0, 25, 300, 105, "BOOM", 80))
        TextRegion.merge(regions, isRightToLeft = false) shouldHaveSize 2
    }

    @Test
    fun `Blocks that would hide each other become one`() {
        val regions =
            listOf(TextRegion(0, 0, 300, 80, "THE HERO", 40), TextRegion(100, 70, 200, 90, "DID IT AGAIN", 20))
        TextRegion.merge(regions, isRightToLeft = false).single().text shouldBe "THE HERO DID IT AGAIN"
    }

    @Test
    fun `Wide lines are one sentence and the bubble next to it stays apart`() {
        // Measured on a real page
        val regions = listOf(
            TextRegion(321, 890, 377, 930, "ARE", 40),
            TextRegion(279, 952, 422, 986, "YOU EVEN", 34),
            TextRegion(276, 1011, 424, 1045, "LISTENING", 34),
            TextRegion(293, 1068, 408, 1103, "TO ME?", 35),
        )
        TextRegion.merge(regions, isRightToLeft = false).single().text shouldBe "ARE YOU EVEN LISTENING TO ME?"

        val left = TextRegion(669, 917, 823, 1054, "ALL YOU DO", 22)
        val right = TextRegion(850, 917, 979, 1009, "AND YET YOU", 22)
        TextRegion.merge(listOf(left, right), isRightToLeft = false) shouldHaveSize 2
    }

    @Test
    fun `Lines of bubbles that reach into each other are not mixed up`() {
        val regions = listOf(
            TextRegion(0, 0, 180, 20, "ONE", 20),
            TextRegion(0, 35, 100, 55, "TWO", 20),
            TextRegion(0, 70, 100, 90, "THREE", 20),
            TextRegion(120, 45, 220, 65, "FOUR", 20),
            TextRegion(120, 80, 220, 100, "FIVE", 20),
        )
        TextRegion.merge(regions, isRightToLeft = false).single().text shouldBe "ONE TWO THREE FOUR FIVE"
    }

    @Test
    fun `The covered places of two texts do not touch`() {
        val first = TextRegion(0, 0, 100, 40, "a", 40)
        val second = TextRegion(0, 50, 100, 90, "b", 40)
        first.margin(listOf(first, second)) shouldBe 5f
        first.margin(listOf(first)) shouldBe 12f
    }

    @Test
    fun `Japanese columns are read from the right`() {
        val regions = listOf(
            TextRegion(0, 0, 20, 100, "行くの", 20),
            TextRegion(30, 0, 50, 100, "どこへ", 20),
        )
        TextRegion.merge(regions, isRightToLeft = true).single().text shouldBe "どこへ行くの"
    }

    @Test
    fun `Lines become one sentence`() {
        TextRegion.clean("I UNDER-\nSTAND\nYOU", hasSpaces = true) shouldBe "I UNDERSTAND YOU"
        TextRegion.clean("どこ\nへ 行く", hasSpaces = false) shouldBe "どこへ行く"
    }

    @Test
    fun `Capitals become a normal sentence`() {
        TextRegion.lowerCapitals("WHERE ARE YOU? I AM HERE.") shouldBe "Where are you? I am here."
        TextRegion.lowerCapitals("Where is Tom?") shouldBe "Where is Tom?"
        TextRegion.lowerCapitals("OK") shouldBe "OK"
    }
}
