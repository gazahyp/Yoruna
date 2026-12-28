package eu.kanade.presentation.music

import io.kotest.matchers.floats.shouldBeWithinPercentageOf
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class HidingShiftTest {

    private fun shift(x: Float) = hidingShift(x, freeWidth = 1000f, startGap = 10f, endGap = 20f, bubbleSize = 100f)

    @Test
    fun `At a side it goes out for the most part`() {
        shift(0f).shouldBeWithinPercentageOf(-65f, 0.1)
        shift(1f).shouldBeWithinPercentageOf(75f, 0.1)
    }

    @Test
    fun `Near a side it covers the way to the edge as well`() {
        shift(0.1f).shouldBeWithinPercentageOf(-165f, 0.1)
        shift(0.9f).shouldBeWithinPercentageOf(175f, 0.1)
    }

    @Test
    fun `Elsewhere it stays`() {
        shift(0.5f) shouldBe 0f
        shift(0.2f) shouldBe 0f
    }
}
