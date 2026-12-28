package eu.kanade.domain.ui

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** How long the user read on each day, next to the time they want to read every day. */
@Inject
@SingleIn(AppScope::class)
class ReadingGoal(private val preferences: UiPreferences) {

    /** Adds [millis] to today. Returns true when that is what reached the goal. */
    @Synchronized
    fun add(millis: Long, today: LocalDate = LocalDate.now()): Boolean {
        if (millis <= 0) return false
        val days = parse(preferences.readingDays.get())
        val before = days[today] ?: 0
        val after = before + millis
        val new = days + (today to after)
        preferences.readingDays.set(format(new, today))
        val minutes = preferences.readingGoalMinutes.get()
        val goal = minutes * MINUTE
        val isReachedNow = goal > 0 && before < goal && after >= goal
        // Old days are dropped and the goal can change, so the record is kept on its own
        if (isReachedNow) {
            preferences.readingRecord.set(
                progress(new, minutes, today, preferences.readingRecord.get()).record,
            )
        }
        return isReachedNow
    }

    fun progress(): Flow<Progress> {
        return combine(
            preferences.readingGoalMinutes.changes(),
            preferences.readingDays.changes(),
            preferences.readingRecord.changes(),
        ) { goal, days, record -> progress(parse(days), goal, LocalDate.now(), record) }
    }

    /**
     * @param streak days in a row that reached the goal. Today only counts once it is reached.
     * @param week minutes of the last seven days, today is the last one.
     * @param record the most days in a row that ever reached the goal.
     */
    data class Progress(
        val goalMinutes: Int = 0,
        val todayMinutes: Int = 0,
        val streak: Int = 0,
        val week: List<Day> = emptyList(),
        val record: Int = 0,
    ) {
        val part: Float
            get() = if (goalMinutes > 0) (todayMinutes.toFloat() / goalMinutes).coerceIn(0f, 1f) else 0f
        val isReached: Boolean
            get() = goalMinutes > 0 && todayMinutes >= goalMinutes
    }

    data class Day(val date: LocalDate, val minutes: Int)

    internal companion object {
        private const val MINUTE = 60_000L
        private const val KEPT_DAYS = 400L

        fun progress(days: Map<LocalDate, Long>, goalMinutes: Int, today: LocalDate, record: Int = 0): Progress {
            val isReached = { day: LocalDate -> goalMinutes > 0 && (days[day] ?: 0) >= goalMinutes * MINUTE }
            val last = if (isReached(today)) today else today.minusDays(1)
            val streak = generateSequence(last) { it.minusDays(1) }.takeWhile(isReached).count()
            val week = (6L downTo 0L).map { today.minusDays(it) }.map { Day(it, ((days[it] ?: 0) / MINUTE).toInt()) }
            var run = 0
            var longest = record
            var previous: LocalDate? = null
            days.keys.filter(isReached).sorted().forEach { day ->
                run = if (previous?.plusDays(1) == day) run + 1 else 1
                longest = maxOf(longest, run)
                previous = day
            }
            return Progress(goalMinutes, week.last().minutes, streak, week, longest)
        }

        fun parse(text: String): Map<LocalDate, Long> = text.split(';').mapNotNull { entry ->
            val (day, millis) = entry.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            try {
                LocalDate.parse(day) to (millis.toLongOrNull() ?: return@mapNotNull null)
            } catch (_: DateTimeParseException) {
                null
            }
        }.toMap()

        fun format(days: Map<LocalDate, Long>, today: LocalDate): String {
            return days.filterKeys { it > today.minusDays(KEPT_DAYS) }.toSortedMap().entries
                .joinToString(";") { (day, millis) -> "$day=$millis" }
        }
    }
}
