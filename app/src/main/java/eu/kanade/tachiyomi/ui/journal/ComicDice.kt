package eu.kanade.tachiyomi.ui.journal

import android.util.LruCache
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.manga.SecretManga
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.manga.Recommendations
import eu.kanade.tachiyomi.ui.manga.SimilarManga
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import mihon.domain.manga.model.toDomainManga
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.service.CategoryLock
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.interactor.GetMangaByUrlAndSourceId
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.model.StubSource
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.source.local.isLocal
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

/** Rolls a random comic that is close to what the user reads from day to day. */
@Inject
@SingleIn(AppScope::class)
class ComicDice(
    private val journal: ReadingJournal,
    private val statuses: ReadingStatuses,
    private val recommendations: Recommendations,
    private val secretManga: SecretManga,
    private val preferences: UiPreferences,
    private val categoryLock: CategoryLock,
    private val sourceManager: SourceManager,
    private val getLibraryManga: GetLibraryManga,
    private val getManga: GetMangaByUrlAndSourceId,
    private val networkToLocalManga: NetworkToLocalManga,
) {
    /** What was asked from the sources, by the id of the comic it looks like, so that the next roll is instant. */
    private val found = LruCache<Long, List<SManga>>(20)

    /** The ids that came up, so that the dice does not show the same comic again and again. */
    private val shown = ArrayDeque<Long>()

    sealed interface Result {
        /** @param because the title of the comic it looks like, or null when it is from the library. */
        data class Found(val manga: Manga, val because: String?) : Result

        /** Nothing was read yet, so there is nothing to go by. */
        data object NoHabits : Result

        data object Nothing : Result
    }

    /** A comic that the user does not have yet, like one that they read a lot. */
    suspend fun rollNew(random: Random = Random): Result = withContext(Dispatchers.IO) {
        val library = getLibraryManga.await()
        val habits = habits(library)
        if (habits.isEmpty()) return@withContext Result.NoHabits
        val known = (library.map { it.manga.title } + habits.keys.map { it.title })
            .mapTo(HashSet(), Recommendations::normalize)

        val left = habits.toMutableMap()
        // A source that hangs must not keep the dice rolling forever
        withTimeoutOrNull<Result?>(ROLL_TIME) {
            repeat(MAX_TRIES) {
                val habit = choose(left.keys.toList(), random) { left.getValue(it).toDouble() }
                    ?: return@withTimeoutOrNull null
                left -= habit
                val comics = newLike(habit, known)
                // The first ones are recommended most, but the last ones have a chance too
                val fresh = comics.filterNot(::wasShown).ifEmpty { comics }
                val order = fresh.withIndex().associate { (index, manga) -> manga.id to 1.0 / (index + 4) }
                choose(fresh, random) { order.getValue(it.id) }
                    ?.let { return@withTimeoutOrNull Result.Found(it, habit.title).also { remember(it.manga) } }
            }
            null
        } ?: Result.Nothing
    }

    /**
     * Comics that the user does not have yet, from their most read ones in turns.
     *
     * @return null when nothing was read yet.
     */
    suspend fun recommend(): Suggestions? = withContext(Dispatchers.IO) {
        val library = getLibraryManga.await()
        val habits = habits(library)
        if (habits.isEmpty()) return@withContext null
        val known = (library.map { it.manga.title } + habits.keys.map { it.title })
            .mapTo(HashSet(), Recommendations::normalize)
        // One after the other, because most of them ask the same source
        val lists = habits.keys.take(MAX_RECOMMENDED_FOR).map { habit ->
            withTimeoutOrNull(ROLL_TIME) { newLike(habit, known) }.orEmpty()
                .map { Result.Found(it, habit.title) }
        }
        val comics = inTurns(lists).distinctBy { Recommendations.normalize(it.manga.title) }.take(MAX_RECOMMENDED)
        val source = habits.entries.groupBy({ it.key.source }, { it.value })
            .filterKeys { id -> sourceManager.getOrStub(id).let { !it.isLocal() && it !is StubSource } }
            .maxByOrNull { it.value.sum() }?.key
        Suggestions(source?.let { sourceName(it) }, comics)
    }

    suspend fun sourceName(id: Long): String = sourceManager.getOrStub(id).name

    /** @property source name of the extension that the user reads most from. */
    data class Suggestions(val source: String?, val comics: List<Result.Found>)

    private suspend fun newLike(habit: Manga, known: Set<String>): List<Manga> =
        similarTo(habit).filter { !it.favorite && Recommendations.normalize(it.title) !in known }

    /** Something to read from the library, more often in the genres that the user reads most. */
    suspend fun rollLibrary(random: Random = Random): Result = withContext(Dispatchers.IO) {
        val library = getLibraryManga.await()
        val genres = genreShares(habits(library).map { (manga, weight) -> manga.genre to weight })
        val status = statuses.get()
        val comics = categoryLock.visible(library) { it.id }.distinctBy { it.id }
            .filter { it.unreadCount > 0 }
            .map { it.manga }
            .filter { (status[ReadingStatuses.keyOf(it)] ?: ReadingStatus.Reading) == ReadingStatus.Reading }
        val fresh = comics.filterNot(::wasShown).ifEmpty { comics }
        val manga = choose(fresh, random) { fit(it.genre, genres) } ?: return@withContext Result.Nothing
        remember(manga)
        Result.Found(manga, null)
    }

    /** The comics that the user read most in the last weeks, without the ones they keep to themselves. */
    private suspend fun habits(library: List<LibraryManga>): Map<Manga, Long> {
        journal.importHistory()
        val secrets = preferences.secretManga.get() + categoryLock.hidden.first().keys
        val today = LocalDate.now()
        val month = YearMonth.from(today)
        val days = listOf(month, month.minusMonths(1), month.minusMonths(2)).flatMap { journal.get(it).values }
        val read = weights(days.flatten()) { it in secrets }
            .mapNotNull { (entry, weight) -> getManga.await(entry.url, entry.source)?.let { it to weight } }
            .filterNot { (manga, _) -> secretManga.isHidden(manga) }
            .toMap()
        if (read.isNotEmpty()) return read
        // Someone who did not read for a while still has a library that says something
        return categoryLock.visible(library) { it.id }.distinctBy { it.id }
            .filter { it.hasStarted && !secretManga.isHidden(it.manga) }
            .take(MAX_HABITS)
            .associate { it.manga to 1L }
    }

    private suspend fun similarTo(manga: Manga): List<Manga> {
        val source = sourceManager.getOrStub(manga.source)
        if (source.isLocal() || source is StubSource) return emptyList()
        return try {
            val entries = found[manga.id]
                ?: recommendations.similar[manga.id]
                ?: SimilarManga.find(source, manga, recommended(manga)).also {
                    if (it.isNotEmpty()) found.put(manga.id, it)
                }
            networkToLocalManga(entries.map { it.toDomainManga(source.id) })
        } catch (e: Throwable) {
            currentCoroutineContext().ensureActive()
            // Extensions can fail here in any way, and another comic may still work
            logcat(LogPriority.WARN, e) { "The dice found nothing" }
            emptyList()
        }
    }

    private suspend fun recommended(manga: Manga): List<Recommendations.Titles> = try {
        recommendations.find(manga.title)
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        // The genres still find something
        emptyList()
    }

    private fun wasShown(manga: Manga) = synchronized(shown) { manga.id in shown }

    private fun remember(manga: Manga) = synchronized(shown) {
        shown -= manga.id
        shown += manga.id
        while (shown.size > MAX_SHOWN) shown.removeFirst()
    }

    companion object {
        private const val MAX_HABITS = 12
        private const val MAX_TRIES = 4
        private const val MAX_RECOMMENDED_FOR = 3
        private const val MAX_RECOMMENDED = 12
        private const val MAX_SHOWN = 30
        private const val ROLL_TIME = 45_000L

        /** A chapter that was finished counts as much as some minutes of reading. */
        private const val CHAPTER_MILLIS = 3 * 60_000L

        /** How much each comic was read, the most read one first. */
        internal fun weights(
            entries: List<JournalEntry>,
            isSecret: (String) -> Boolean = { false },
        ): List<Pair<JournalEntry, Long>> = entries
            .groupBy { it.key }
            .filterKeys { !isSecret(it) }
            .map { (_, same) -> same.last() to same.sumOf { it.millis + it.chapters * CHAPTER_MILLIS } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(MAX_HABITS)

        /** How much of the reading goes to each genre, where the favourite one has 1. */
        internal fun genreShares(read: List<Pair<List<String>?, Long>>): Map<String, Double> {
            val sums = HashMap<String, Long>()
            read.forEach { (genres, weight) ->
                genres.orEmpty().map { it.trim().lowercase() }.distinct().forEach { sums.merge(it, weight, Long::plus) }
            }
            val most = sums.values.maxOrNull()?.takeIf { it > 0 } ?: return emptyMap()
            return sums.mapValues { it.value.toDouble() / most }
        }

        /** Every comic has a chance, and one with the favourite genres has several. */
        internal fun fit(genres: List<String>?, shares: Map<String, Double>): Double {
            return 1 +
                genres.orEmpty().map { shares[it.trim().lowercase()] ?: 0.0 }.sortedDescending().take(3).sum() * 2
        }

        /** The first of each list, then the second of each, and so on. */
        internal fun <T> inTurns(lists: List<List<T>>): List<T> =
            (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { index -> lists.mapNotNull { it.getOrNull(index) } }

        /** One of [items], where a higher [weight] comes up more often. */
        internal fun <T> choose(items: List<T>, random: Random, weight: (T) -> Double): T? {
            if (items.isEmpty()) return null
            val weights = items.map { weight(it).coerceAtLeast(0.0) }
            var place = random.nextDouble() * weights.sum()
            items.forEachIndexed { index, item ->
                place -= weights[index]
                if (place < 0) return item
            }
            return items.last()
        }
    }
}
