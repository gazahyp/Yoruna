package eu.kanade.tachiyomi.ui.manga

import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.SManga
import tachiyomi.domain.manga.model.Manga
import java.util.Collections
import java.util.IdentityHashMap

/**
 * Finds entries that look like another one in the same source.
 */
object SimilarManga {

    private const val MAX_RESULTS = 20
    private const val ENOUGH = 5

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

    suspend fun find(source: Source, manga: Manga): List<SManga> {
        val found = LinkedHashMap<String, SManga>()

        suspend fun search(query: String, filters: FilterList) {
            source.getSearchManga(1, query, filters).mangas
                .filter { it.url != manga.url && !it.title.equals(manga.title, ignoreCase = true) }
                .forEach { found.getOrPut(it.url) { it } }
        }

        fun newFilters() = source.getFilterList().also(::sortByPopularity)

        val genres = genres(manga)
        val filters = newFilters()
        val selected = select(filters, genres, MAX_GENRES)
        if (selected > 0) {
            search("", filters)
        }
        if (selected > 1 && found.size < ENOUGH) {
            val wider = newFilters()
            select(wider, genres, 1)
            search("", wider)
        }
        if (found.isEmpty()) {
            titleWord(manga.title)?.let { search(it, source.getFilterList()) }
        }
        return found.values.take(MAX_RESULTS)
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
