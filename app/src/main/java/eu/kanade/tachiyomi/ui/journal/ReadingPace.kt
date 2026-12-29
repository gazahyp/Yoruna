package eu.kanade.tachiyomi.ui.journal

import dev.zacsweers.metro.Inject
import tachiyomi.domain.history.repository.HistoryRepository

/** How long the user needs for a chapter, from what they read before. */
@Inject
class ReadingPace(private val historyRepository: HistoryRepository) {

    /** The milliseconds for a chapter of one comic. Falls back to all comics, and then to [DEFAULT]. */
    suspend fun ofChapter(mangaId: Long): Long {
        return average(historyRepository.getHistoryByMangaId(mangaId).map { it.readDuration }) ?: ofAll().usual
    }

    suspend fun ofAll(): All {
        val ids = historyRepository.getReadDurationPerManga().keys.toList()
        val history = historyRepository.getHistoryByMangaIds(ids).mapValues { (_, rows) ->
            rows.map { it.readDuration }
        }
        return All(
            perManga = history.mapNotNull { (id, durations) -> average(durations)?.let { id to it } }.toMap(),
            usual = average(history.values.flatten()) ?: DEFAULT,
        )
    }

    class All(private val perManga: Map<Long, Long>, val usual: Long) {
        fun ofChapter(mangaId: Long): Long = perManga[mangaId] ?: usual
    }

    companion object {
        const val DEFAULT = 5 * 60_000L

        // Only looked into, or left open for hours
        private const val SHORTEST = 20_000L
        private const val LONGEST = 60 * 60_000L

        /** The middle one, because one chapter that stayed open would pull an average up. Null when too few are known. */
        internal fun average(durations: List<Long>): Long? {
            val real = durations.filter { it in SHORTEST..LONGEST }.sorted()
            return if (real.size < 2) null else real[real.size / 2]
        }

        fun toMinutes(millis: Long): Int = ((millis + 30_000) / 60_000).toInt().coerceAtLeast(1)
    }
}
