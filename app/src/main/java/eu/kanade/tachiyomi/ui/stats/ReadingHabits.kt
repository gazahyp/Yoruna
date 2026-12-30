package eu.kanade.tachiyomi.ui.stats

import eu.kanade.presentation.more.stats.data.StatsData.Habits.Genre
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import tachiyomi.domain.history.model.ReadTime
import tachiyomi.domain.manga.model.Manga

/** What the user likes to read, and when. Both count the time that was spent, not the number of chapters. */
internal object ReadingHabits {

    private const val GENRES = 5
    private const val HOURS = 24

    /** The genres of [manga] that were read the longest, most first. */
    fun favoriteGenres(times: List<ReadTime>, manga: List<Manga>): List<Genre> {
        val durations = times.groupingBy { it.mangaId }.fold(0L) { sum, time -> sum + time.readDuration }
        return manga
            .flatMap { entry ->
                val duration = durations[entry.id] ?: return@flatMap emptyList()
                entry.genre.orEmpty()
                    .map { it.trim() }
                    // Some sources put things such as "Content rating: Safe" between the genres
                    .filter { it.isNotEmpty() && ':' !in it }
                    .distinctBy { it.lowercase() }
                    .map { Genre(it, duration) }
            }
            .groupBy { it.name.lowercase() }
            .values
            .map { same -> Genre(same.first().name, same.sumOf { it.readDuration }) }
            .sortedByDescending { it.readDuration }
            .take(GENRES)
    }

    /** The reading time in each hour of the day, or an empty list when nothing was read. */
    fun durationPerHour(times: List<ReadTime>, timeZone: TimeZone): List<Long> {
        if (times.isEmpty()) return emptyList()
        val durations = LongArray(HOURS)
        times.forEach { durations[it.readAt.toLocalDateTime(timeZone).hour] += it.readDuration }
        return durations.toList()
    }
}
