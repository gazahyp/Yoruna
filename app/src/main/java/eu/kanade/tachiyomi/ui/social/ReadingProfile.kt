package eu.kanade.tachiyomi.ui.social

import dev.zacsweers.metro.Inject
import eu.kanade.domain.manga.SecretManga
import eu.kanade.domain.ui.ReadingGoal
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.flow.first
import tachiyomi.domain.category.service.CategoryLock
import tachiyomi.domain.history.repository.HistoryRepository
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.track.interactor.GetTracksPerManga

/** The library as others may see it: without the comics that are read in secret, or that are locked right now. */
@Inject
class ReadingProfile(
    private val getLibraryManga: GetLibraryManga,
    private val historyRepository: HistoryRepository,
    private val getTracksPerManga: GetTracksPerManga,
    private val trackerManager: TrackerManager,
    private val secretManga: SecretManga,
    private val readingGoal: ReadingGoal,
    private val categoryLock: CategoryLock,
) {
    data class Entry(
        val manga: Manga,
        val categories: List<Long>,
        val readDuration: Long,
        val readCount: Long,
        val isFinished: Boolean,
    )

    /** @param entries the most read first. */
    data class Profile(
        val entries: List<Entry>,
        val secrets: List<Entry>,
        val progress: ReadingGoal.Progress,
    ) {
        val readDuration: Long
            get() = entries.sumOf { it.readDuration }
        val readCount: Long
            get() = entries.sumOf { it.readCount }
        val finishedCount: Int
            get() = entries.count { it.isFinished }

        /** The favourites count more than what was only added. */
        val genres: List<String>
            get() = entries
                .flatMap { entry -> entry.manga.genre.orEmpty().map { it.trim() to if (entry.readCount > 0) 3 else 1 } }
                // Some sources put things such as "Content rating: Safe" between the genres
                .filter { it.first.isNotEmpty() && ':' !in it.first }
                .groupBy({ it.first.lowercase() }, { it })
                .values
                .sortedByDescending { group -> group.sumOf { it.second } }
                .map { it.first().first }
    }

    suspend fun load(): Profile {
        val durations = historyRepository.getReadDurationPerManga()
        val (secrets, entries) = categoryLock.visible(getLibraryManga.await()) { it.id }
            .distinctBy { it.id }
            .map {
                Entry(
                    manga = it.manga,
                    categories = it.categories,
                    readDuration = durations[it.id] ?: 0,
                    readCount = it.readCount,
                    isFinished = it.manga.status.toInt() == SManga.COMPLETED && it.hasStarted && it.unreadCount == 0L,
                )
            }
            .sortedWith(compareByDescending<Entry> { it.readDuration }.thenByDescending { it.readCount })
            .partition { it.manga in secretManga }
        return Profile(entries, secrets, readingGoal.progress().first())
    }

    /** The score that the user gave on a tracker, from 1 to 10. */
    suspend fun scoreOf(mangaId: Long): Double? {
        return getTracksPerManga.await()[mangaId].orEmpty()
            .filter { it.score > 0 }
            .mapNotNull { trackerManager.get(it.trackerId)?.get10PointScore(it) }
            .maxOrNull()
    }
}
