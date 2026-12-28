package eu.kanade.domain.ui

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import java.time.LocalDate

class ReadingGoalTest {

    private val today = LocalDate.of(2026, 12, 28)
    private val preferences = UiPreferences(InMemoryPreferenceStore())
    private val goal = ReadingGoal(preferences)

    private fun minutes(count: Int) = count * 60_000L

    @Test
    fun `The goal is reached once a day`() {
        preferences.readingGoalMinutes.set(10)
        goal.add(minutes(6), today) shouldBe false
        goal.add(minutes(5), today) shouldBe true
        goal.add(minutes(5), today) shouldBe false
        goal.add(minutes(10), today.plusDays(1)) shouldBe true
    }

    @Test
    fun `Without a goal the time still counts`() {
        preferences.readingGoalMinutes.set(0)
        goal.add(minutes(6), today) shouldBe false
        ReadingGoal.parse(preferences.readingDays.get()) shouldBe mapOf(today to minutes(6))
    }

    @Test
    fun `A streak ends with the first day that missed the goal`() {
        val days = mapOf(
            today.minusDays(1) to minutes(20),
            today.minusDays(2) to minutes(15),
            today.minusDays(3) to minutes(14),
            today.minusDays(4) to minutes(60),
        )
        ReadingGoal.progress(days, 15, today).run { todayMinutes to streak } shouldBe (0 to 2)
        ReadingGoal.progress(days + (today to minutes(15)), 15, today).run { todayMinutes to streak } shouldBe (15 to 3)
        ReadingGoal.progress(days, 0, today).streak shouldBe 0
    }

    @Test
    fun `The record is the longest streak and stays when a later one is shorter`() {
        val days = (4L..8L).associate { today.minusDays(it) to minutes(20) } + (today.minusDays(1) to minutes(20))
        ReadingGoal.progress(days, 15, today).run { streak to record } shouldBe (1 to 5)
        ReadingGoal.progress(days, 15, today, record = 9).record shouldBe 9

        preferences.readingGoalMinutes.set(10)
        (0L..2L).forEach { goal.add(minutes(10), today.plusDays(it)) }
        preferences.readingRecord.get() shouldBe 3
        goal.add(minutes(10), today.plusDays(1000))
        preferences.readingRecord.get() shouldBe 3
    }

    @Test
    fun `The week ends today and shows days without reading`() {
        val days = mapOf(
            today to minutes(12),
            today.minusDays(6) to minutes(30),
            today.minusDays(7) to minutes(99),
        )
        val week = ReadingGoal.progress(days, 0, today).week
        week.map { it.minutes } shouldBe listOf(30, 0, 0, 0, 0, 0, 12)
        week.last().date shouldBe today
    }

    @Test
    fun `Old days and broken text are dropped`() {
        val text = ReadingGoal.format(mapOf(today to 5L, today.minusDays(500) to 9L), today)
        text shouldBe "2026-12-28=5"
        ReadingGoal.parse("x;2026-12-28=5;2026-99-01=1;2026-12-27=y") shouldBe mapOf(today to 5L)
    }
}
