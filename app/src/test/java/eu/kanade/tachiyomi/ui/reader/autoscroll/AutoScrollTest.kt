package eu.kanade.tachiyomi.ui.reader.autoscroll

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import kotlin.math.abs

class AutoScrollTest {

    @Test
    fun `Higher speeds move faster and stay shorter on a page`() {
        val speeds = AutoScroll.MIN_SPEED..AutoScroll.MAX_SPEED
        speeds.map(AutoScroll::dpPerSecond).zipWithNext().all { (a, b) -> a < b } shouldBe true
        speeds.map(AutoScroll::pageDurationNanos).zipWithNext().all { (a, b) -> a > b } shouldBe true
        AutoScroll.pageDurationNanos(AutoScroll.MIN_SPEED) shouldBe 20_000_000_000L
    }

    @Test
    fun `Slow speeds don't lose the part of a pixel`() {
        val motion = AutoScroll.StripMotion(density = 1f)
        val moved = (1..600).sumOf { motion.advance(16_666_667L, AutoScroll.MIN_SPEED) }
        (abs(moved - 240) <= 1) shouldBe true
    }

    @Test
    fun `Labels follow the speed`() {
        AutoScroll.pageSeconds(AutoScroll.MIN_SPEED) shouldBe 20
        AutoScroll.pageSeconds(AutoScroll.MAX_SPEED) shouldBe 2
        (AutoScroll.MIN_SPEED..AutoScroll.MAX_SPEED).map(AutoScroll::paceOf).distinct() shouldBe
            AutoScroll.Pace.entries
    }

    @Test
    fun `A long frame doesn't jump`() {
        AutoScroll.frameNanos(0, 5_000_000_000L) shouldBe 100_000_000L
        AutoScroll.frameNanos(10, 5) shouldBe 0L
    }
}
