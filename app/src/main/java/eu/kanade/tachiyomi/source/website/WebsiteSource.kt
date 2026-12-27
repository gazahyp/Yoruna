package eu.kanade.tachiyomi.source.website

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.nodes.Document
import java.util.concurrent.ConcurrentHashMap

/** Reads a site the user added, without an extension. See [WebsiteParser] for how. */
class WebsiteSource(private val website: Website) : HttpSource() {

    override val id: Long = website.id
    override val name: String = website.name
    override val lang: String = Website.LANG
    override val supportsLatest: Boolean = false

    private val listUrl = website.url.toHttpUrl()
    override val baseUrl: String = listUrl.newBuilder().encodedPath("/").query(null).fragment(null).build()
        .toString()
        .removeSuffix("/")

    /** Where the pages after the first one are, known once the page before it was read. */
    private val nextPages = ConcurrentHashMap<Pair<String, Int>, String>()

    override fun toString(): String = name

    override fun getHomeUrl(): String = website.url

    override fun headersBuilder(): Headers.Builder = super.headersBuilder().add("Referer", "$baseUrl/")

    private suspend fun load(url: String): Document = client.newCall(GET(url, headers)).awaitSuccess().asJsoup()

    override suspend fun getPopularManga(page: Int): MangasPage = getList("", page) { load(website.url) }

    override suspend fun getLatestUpdates(page: Int): MangasPage = getPopularManga(page)

    override suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage {
        if (query.isBlank()) return getPopularManga(page)
        if (page > 1) return getList(query, page) { error("The first page is not read again") }

        val list = load(website.url)
        val searchUrl = WebsiteParser.searchUrl(list, query)
        if (searchUrl != null) return getList(query, page) { load(searchUrl) }
        val matches = parseTitles(list).filter { it.title.contains(query, ignoreCase = true) }
        return MangasPage(matches, hasNextPage = false)
    }

    private suspend fun getList(query: String, page: Int, loadFirst: suspend () -> Document): MangasPage {
        val document = if (page == 1) {
            loadFirst()
        } else {
            load(nextPages[query to page] ?: return MangasPage(emptyList(), hasNextPage = false))
        }
        val titles = parseTitles(document)
        val next = WebsiteParser.nextPage(document)?.takeIf { titles.isNotEmpty() }
        if (next != null) nextPages[query to page + 1] = next
        return MangasPage(titles, hasNextPage = next != null)
    }

    private fun parseTitles(document: Document): List<SManga> {
        val titles = WebsiteParser.titles(document)
        // The site of a single comic lists its episodes right away
        if (titles.isEmpty() && WebsiteParser.chapters(document).isNotEmpty()) {
            val details = WebsiteParser.details(document)
            return listOf(
                SManga.create().apply {
                    setUrlWithoutDomain(website.url)
                    title = website.name
                    thumbnail_url = details.cover
                },
            )
        }
        return titles.map {
            SManga.create().apply {
                url = it.path
                title = it.name
                thumbnail_url = it.cover
            }
        }
    }

    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate {
        val document = load(baseUrl + manga.url)
        val details = WebsiteParser.details(document)
        val updated = SManga.create().apply {
            url = manga.url
            title = manga.title
            thumbnail_url = manga.thumbnail_url ?: details.cover
            description = details.description
            genre = details.genres.joinToString().ifEmpty { null }
            initialized = true
        }
        val found = WebsiteParser.chapters(document).map {
            SChapter.create().apply {
                url = it.path
                name = it.name
            }
        }
        // Without a chapter list, the page itself may hold the images
        val readable = found.ifEmpty {
            if (WebsiteParser.pages(document).isEmpty()) return@ifEmpty emptyList()
            listOf(
                SChapter.create().apply {
                    url = manga.url
                    name = details.name ?: manga.title
                    chapter_number = 1f
                },
            )
        }
        return SMangaUpdate(updated, readable)
    }

    override suspend fun getPageList(chapter: SChapter): List<Page> {
        val document = load(baseUrl + chapter.url)
        return WebsiteParser.pages(document).mapIndexed { index, image -> Page(index, document.location(), image) }
    }
}
