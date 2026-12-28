package eu.kanade.tachiyomi.ui.manga

import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import tachiyomi.domain.manga.model.Manga
import java.util.Collections
import java.util.IdentityHashMap

/**
 * Finds entries that look like another one in the same source.
 */
object SimilarManga {

    private const val MAX_RESULTS = 20
    private const val ENOUGH = 5

    /** So many recommended titles need no others that only share a genre. */
    private const val PLENTY = 8
    private const val MAX_TITLES = 12
    private const val MAX_SEARCHES = 3
    private const val TITLES_TIME = 20_000L

    /** The first search uses this many genres at once, the next one only the first of them. */
    private const val MAX_GENRES = 3

    /** Say how something is published, not what it is about. */
    private val notAboutTheStory = setOf(
        "manga", "manhwa", "manhua", "webtoon", "webtoons", "comic", "comics", "web comic", "long strip",
        "full color", "official colored", "fan colored", "adaptation", "award winning", "oneshot", "one shot",
        "4-koma", "anthology", "doujinshi", "self-published", "user created", "safe", "suggestive",
        "ongoing", "completed", "popular", "hot", "new",
    )

    /** Fit so many entries that they say little, so the other genres go first. */
    private val broad = setOf(
        "action", "adventure", "comedy", "drama", "fantasy", "romance", "slice of life", "school life",
        "supernatural", "shounen", "shoujo", "seinen", "josei",
    )

    private val sortName = Regex("sort|order|urut", RegexOption.IGNORE_CASE)
    private val popular = Regex("popular|populer|follow|most view|views|rating", RegexOption.IGNORE_CASE)

    /** @param recommended titles that go first, when the source has them. */
    suspend fun find(
        source: Source,
        manga: Manga,
        recommended: List<Recommendations.Titles> = emptyList(),
    ): List<SManga> {
        val found = LinkedHashMap<String, SManga>()

        fun add(entries: List<SManga>) = entries
            .filter { it.url != manga.url && !it.title.equals(manga.title, ignoreCase = true) }
            .forEach { found.getOrPut(it.url) { it } }

        suspend fun search(query: String, filters: FilterList) = add(source.getSearchManga(1, query, filters).mangas)

        add(findTitles(source, recommended))
        if (found.size >= PLENTY) return found.values.take(MAX_RESULTS)
        try {
            searchByGenre(source, manga, ::search) { found.size }
        } catch (e: Throwable) {
            currentCoroutineContext().ensureActive()
            if (found.isEmpty()) throw e
        }
        return found.values.take(MAX_RESULTS)
    }

    /** Looks up [titles] in the source, a few at a time, and keeps their order. */
    private suspend fun findTitles(
        source: Source,
        titles: List<Recommendations.Titles>,
    ): List<SManga> = coroutineScope {
        val places = Semaphore(MAX_SEARCHES)
        // A source that is slow or refuses so many searches must not hold up the others
        val found = arrayOfNulls<SManga>(MAX_TITLES)
        withTimeoutOrNull(TITLES_TIME) {
            titles.take(MAX_TITLES).mapIndexed { index, title ->
                async { places.withPermit { found[index] = findTitle(source, title) } }
            }.awaitAll()
        }
        found.filterNotNull()
    }

    private suspend fun findTitle(source: Source, titles: Recommendations.Titles): SManga? {
        for (name in titles.main) {
            val entries = try {
                source.getSearchManga(1, name, source.getFilterList()).mangas
            } catch (_: Throwable) {
                currentCoroutineContext().ensureActive()
                return null
            }
            // The one with the very name goes before one that is only spelled like it,
            val fitting = entries.filter { titles.fits(it.title) }
            val key = Recommendations.normalize(name)
            // and the shortest of those before its editions, such as one that fans coloured
            val exact = fitting.filter { Recommendations.normalize(it.title) == key }.minByOrNull { it.title.length }
            (exact ?: fitting.firstOrNull())?.let { return it }
        }
        return null
    }

    private suspend fun searchByGenre(
        source: Source,
        manga: Manga,
        search: suspend (String, FilterList) -> Unit,
        count: () -> Int,
    ) {
        fun newFilters() = source.getFilterList().also(::sortByPopularity)

        val genres = genres(manga)
        val filters = newFilters()
        val selected = select(filters, genres, MAX_GENRES)
        if (selected > 0) {
            search("", filters)
        }
        if (selected > 1 && count() < ENOUGH) {
            val wider = newFilters()
            select(wider, genres, 1)
            search("", wider)
        }
        if (count() == 0) {
            titleWord(manga.title)?.let { search(it, source.getFilterList()) }
        }
    }

    fun genres(manga: Manga): List<String> {
        return manga.genre.orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.lowercase() !in notAboutTheStory }
            .sortedBy { it.lowercase() in broad }
    }

    /** What many people read is most likely to have chapters and to be worth a look. */
    fun sortByPopularity(filters: FilterList) {
        for (filter in filters) {
            if (filter is Filter.Sort) {
                val index = filter.values.indexOfFirst(popular::containsMatchIn)
                if (index != -1) filter.state = Filter.Sort.Selection(index, ascending = false)
            } else if (filter is Filter.Select<*> && sortName.containsMatchIn(filter.name)) {
                val index = filter.values.indexOfFirst { popular.containsMatchIn(it.toString()) }
                if (index != -1) filter.state = index
            }
        }
    }

    /**
     * Turns on the filters for the first [limit] genres that the source knows.
     *
     * @return how many were turned on.
     */
    fun select(filters: FilterList, genres: List<String>, limit: Int): Int {
        // Filters are equal by their state, which changes here
        val used = Collections.newSetFromMap(IdentityHashMap<Filter<*>, Boolean>())
        var count = 0
        for (genre in genres) {
            if (count == limit) break
            if (filters.any { select(it, genre, used) }) count++
        }
        return count
    }

    private fun select(filter: Filter<*>, genre: String, used: MutableSet<Filter<*>>): Boolean {
        return when (filter) {
            is Filter.Group<*> -> filter.state.any { it is Filter<*> && it.name.equals(genre, true) && turnOn(it) }
            // Holds one choice, so the first genre keeps it
            is Filter.Select<*> -> {
                val index = filter.values.indexOfFirst { it is String && it.equals(genre, true) }
                if (index == -1 || !used.add(filter)) return false
                filter.state = index
                true
            }
            else -> false
        }
    }

    private fun turnOn(filter: Filter<*>): Boolean {
        when (filter) {
            is Filter.TriState -> filter.state = Filter.TriState.STATE_INCLUDE
            is Filter.CheckBox -> filter.state = true
            else -> return false
        }
        return true
    }

    /** The longest word tells the most: "Leveling" in "Solo Leveling". */
    fun titleWord(title: String): String? {
        return title.split(Regex("[^\\p{L}\\p{N}']+"))
            .filter { it.length > 3 }
            .maxByOrNull { it.length }
    }
}
