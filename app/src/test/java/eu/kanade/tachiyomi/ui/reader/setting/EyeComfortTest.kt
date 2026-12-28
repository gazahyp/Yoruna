package eu.kanade.tachiyomi.ui.reader.setting

import androidx.compose.ui.graphics.Color
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalTime

class EyeComfortTest {

    @Test
    fun `The night filter fades in and out`() {
        fun at(hour: Int, minute: Int = 0) = NightFilter.partOfNight(LocalTime.of(hour, minute))
        at(12) shouldBe 0f
        at(18, 59) shouldBe 0f
        at(19) shouldBe 0f
        at(19, 30) shouldBe 0.5f
        at(20) shouldBe 1f
        at(0) shouldBe 1f
        at(5) shouldBe 1f
        at(5, 30) shouldBe 0.5f
        at(6) shouldBe 0f
    }

    @Test
    fun `The night can have other hours`() {
        fun at(hour: Int, minute: Int, start: Int, end: Int) =
            NightFilter.partOfNight(LocalTime.of(hour, minute), start * 60, end * 60)
        // By day, for someone who works at night
        at(12, 0, start = 8, end = 16) shouldBe 1f
        at(20, 0, start = 8, end = 16) shouldBe 0f
        // Two hours, with half an hour to come and go
        at(23, 15, start = 23, end = 1) shouldBe 0.5f
        at(0, 0, start = 23, end = 1) shouldBe 1f
        at(1, 0, start = 23, end = 1) shouldBe 0f
        // Always
        at(3, 0, start = 7, end = 7) shouldBe 1f
        at(7, 0, start = 7, end = 7) shouldBe 1f
    }

    @Test
    fun `Nothing is drawn by day or when it is off`() {
        NightFilter.STRONG.colorAt(LocalTime.NOON) shouldBe null
        NightFilter.OFF.colorAt(LocalTime.MIDNIGHT) shouldBe null
        NightFilter.STRONG.colorAt(LocalTime.MIDNIGHT) shouldBe Color(0xFFFFB870)
    }

    @Test
    fun `A break comes after the chosen time and then counts again`() {
        val eyeBreak = EyeBreak()
        val breaks = (0L..61 * 60_000L step EyeBreak.STEP).filter { eyeBreak.tick(it, 30) }
        breaks shouldBe listOf(30 * 60_000L, 60 * 60_000L)
    }

    @Test
    fun `A rest starts the count over, a short pause does not`() {
        val eyeBreak = EyeBreak()
        fun read(from: Long, minutes: Int) =
            (from..from + minutes * 60_000L step EyeBreak.STEP).any { eyeBreak.tick(it, 20) }

        read(from = 0, minutes = 15) shouldBe false
        // Away for 2 minutes
        read(from = 17 * 60_000L, minutes = 4) shouldBe false
        read(from = 21 * 60_000L, minutes = 1) shouldBe true
        read(from = 22 * 60_000L, minutes = 15) shouldBe false
        // Away for 10 minutes
        read(from = 47 * 60_000L, minutes = 15) shouldBe false
    }

    @Test
    fun `Without a chosen time there is no break`() {
        val eyeBreak = EyeBreak()
        (0L..200 * 60_000L step EyeBreak.STEP).any { eyeBreak.tick(it, 0) } shouldBe false
    }
}
