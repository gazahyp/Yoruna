package eu.kanade.tachiyomi.ui.manga

import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.SManga
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.manga.model.Manga

class SimilarMangaTest {

    private class Tag(name: String) : Filter.TriState(name)
    private class Box(name: String) : Filter.CheckBox(name)
    private class Tags(tags: List<Filter<*>>) : Filter.Group<Filter<*>>("Genre", tags)
    private class Kind(values: Array<String>) : Filter.Select<String>("Kind", values)

    private fun filters() = FilterList(
        Tags(listOf(Tag("Action"), Tag("Drama"), Box("Magic"))),
        Kind(arrayOf("All", "Romance", "Sports")),
    )

    private fun manga(title: String, vararg genres: String) =
        Manga.create().copy(url = "/self", title = title, genre = genres.toList())

    private fun entry(url: String) = SManga.create().apply {
        this.url = url
        title = url
    }

    /** Answers a search with the names of the filters that are on. */
    private fun source(filters: () -> FilterList, answer: (String, Set<String>) -> List<SManga>) = mockk<Source> {
        every { getFilterList() } answers { filters() }
        coEvery { getSearchManga(any(), any(), any()) } answers {
            MangasPage(answer(secondArg(), chosen(thirdArg())), false)
        }
    }

    private fun chosen(filters: FilterList): Set<String> = filters.flatMap { filter ->
        when (filter) {
            is Tags -> filter.state.filter { it.state == 1 || it.state == true }.map { it.name }
            is Kind -> listOfNotNull(filter.values[filter.state].takeIf { filter.state != 0 })
            else -> emptyList()
        }
    }.toSet()

    @Test
    fun `turns on known genres up to the limit`() {
        val filters = filters()
        assertEquals(3, SimilarManga.select(filters, listOf("Unknown", "drama", "Magic", "Sports", "Action"), 3))
        assertEquals(setOf("Drama", "Magic", "Sports"), chosen(filters))
    }

    @Test
    fun `a single choice keeps the first genre`() {
        val filters = filters()
        assertEquals(1, SimilarManga.select(filters, listOf("Romance", "Sports"), 3))
        assertEquals(setOf("Romance"), chosen(filters))
    }

    @Test
    fun `leaves out genres that only tell the format`() {
        assertEquals(listOf("Action"), SimilarManga.genres(manga("A", "Manhwa", " Action ", "Long Strip", "")))
    }

    @Test
    fun `genres that say more go first`() {
        assertEquals(listOf("Magic", "Action", "Drama"), SimilarManga.genres(manga("A", "Action", "Drama", "Magic")))
    }

    @Test
    fun `asks for popular entries first`() {
        val sort = object : Filter.Sort("Sort", arrayOf("Title", "Number of follows")) {}
        val order = object : Filter.Select<String>("Order by", arrayOf("Latest", "Popular")) {}
        val status = object : Filter.Select<String>("Status", arrayOf("Any", "Popular")) {}
        SimilarManga.sortByPopularity(FilterList(sort, order, status))
        assertEquals(Filter.Sort.Selection(1, false), sort.state)
        assertEquals(1, order.state)
        assertEquals(0, status.state)
    }

    @Test
    fun `searches wider when few match all genres, and leaves out itself`() = runBlocking {
        val source = source(::filters) { _, on ->
            if (on.size > 1) listOf(entry("/self"), entry("/both")) else listOf(entry("/both"), entry("/one"))
        }
        val found = SimilarManga.find(source, manga("Hero", "Action", "Drama"))
        assertEquals(listOf("/both", "/one"), found.map { it.url })
    }

    @Test
    fun `searches by title when the source has no genres`() = runBlocking {
        val source = source({ FilterList() }) { query, _ ->
            if (query ==
                "Leveling"
            ) {
                listOf(entry("/x"))
            } else {
                emptyList()
            }
        }
        assertEquals(listOf("/x"), SimilarManga.find(source, manga("Solo Leveling", "Action")).map { it.url })
        assertEquals(null, SimilarManga.titleWord("One"))
    }
}
