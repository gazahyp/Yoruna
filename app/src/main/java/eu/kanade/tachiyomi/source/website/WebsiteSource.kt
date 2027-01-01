package eu.kanade.tachiyomi.source.website

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.asJsoup
import kotlinx.coroutines.CancellationException
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.jsoup.nodes.Document
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** Reads a site the user added, without an extension. See [WebsiteParser] for how. */
class WebsiteSource(
    private val website: Website,
    private val browser: WebsiteBrowser,
) : HttpSource() {

    override val id: Long = website.id
    override val name: String = website.name
    override val lang: String = Website.LANG
    override val supportsLatest: Boolean = false

    private val listUrl = website.url.toHttpUrl()
    override val baseUrl: String = listUrl.origin()

    /** Where the site is now. Comic sites move a lot, and the old address often only leads to the new front page. */
    @Volatile
    private var movedTo: String? = null

    /** Whether the site stays empty until its scripts have run. */
    @Volatile
    private var needsBrowser = false

    /** Where the pages after the first one are, known once the page before it was read. */
    private val nextPages = ConcurrentHashMap<Pair<String, Int>, String>()

    override fun toString(): String = name

    override fun getHomeUrl(): String = website.url

    override fun headersBuilder(): Headers.Builder = super.headersBuilder().add("Referer", "$baseUrl/")

    /** Names the page the site is at now as the one that shows the images, since many sites refuse any other. */
    override val client: OkHttpClient by lazy {
        network.client.newBuilder()
            .addInterceptor { chain ->
                val origin = movedTo
                val request = chain.request()
                if (origin == null ||
                    request.header("Referer") != "$baseUrl/"
                ) {
                    return@addInterceptor chain.proceed(request)
                }
                chain.proceed(request.newBuilder().header("Referer", "$origin/").build())
            }
            .build()
    }

    private suspend fun load(url: String): Document = client.newCall(GET(url, headers)).awaitSuccess().asJsoup()

    /** Loads [url], with its scripts when [count] finds nothing without them. */
    private suspend fun load(url: String, count: (Document) -> Int): Document {
        val plain = if (needsBrowser) null else runCatching { load(url) }
        plain?.exceptionOrNull()?.let {
            // Some sites only turn away what isn't a browser
            if (it !is HttpException || it.code !in BROWSER_ONLY_CODES) throw it
        }
        plain?.getOrNull()?.let { if (count(it) > 0) return it }
        val rendered = browser.load(url, headers, count)
        if (rendered != null) {
            needsBrowser = true
            return rendered
        }
        return (plain ?: runCatching { load(url) }).getOrThrow()
    }

    private suspend fun loadList(): Document {
        var document = load(website.url) {
            maxOf(
                parseTitles(it).size,
                if (WebsiteParser.portalTarget(it) !=
                    null
                ) {
                    1
                } else {
                    0
                },
            )
        }
        if (parseTitles(document).isEmpty()) {
            WebsiteParser.portalTarget(document)?.let { url -> document = load(url) { parseTitles(it).size } }
        }
        rememberAddress(document)
        return document
    }

    private fun rememberAddress(document: Document) {
        document.location().toHttpUrlOrNull()?.let { movedTo = it.origin().takeIf { origin -> origin != baseUrl } }
    }

    /** Loads a page of a title, also when the site has moved since the title was added. */
    private suspend fun loadPath(path: String, count: (Document) -> Int): Document {
        val origin = movedTo ?: baseUrl
        val document = runCatching { load(origin + path, count) }
        document.getOrNull()?.takeIf { count(it) > 0 }?.let {
            rememberAddress(it)
            return it
        }
        document.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        runCatching { loadList() }.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        val newOrigin = movedTo ?: baseUrl
        return if (newOrigin == origin) document.getOrThrow() else load(newOrigin + path, count)
    }

    override suspend fun getPopularManga(page: Int): MangasPage {
        val list = getList("", page, ::loadList)
        // An empty list would look as if the site had no comics
        if (page == 1 && list.mangas.isEmpty()) throw IOException(browser.nothingFoundMessage)
        return list
    }

    override suspend fun getLatestUpdates(page: Int): MangasPage = getPopularManga(page)

    override suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage {
        if (query.isBlank()) return getPopularManga(page)
        if (page > 1) return getList(query, page) { error("The first page is not read again") }

        val list = loadList()
        val searchUrl = WebsiteParser.searchUrl(list, query)
        if (searchUrl != null && !needsBrowser) return getList(query, page) { load(searchUrl) }
        val matches = parseTitles(list).filter { it.title.contains(query, ignoreCase = true) }
        return MangasPage(matches, hasNextPage = false)
    }

    private suspend fun getList(query: String, page: Int, loadFirst: suspend () -> Document): MangasPage {
        val document = if (page == 1) {
            loadFirst()
        } else {
            val next = nextPages[query to page] ?: return MangasPage(emptyList(), hasNextPage = false)
            load(next) { parseTitles(it).size }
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
        val document = loadPath(manga.url) {
            WebsiteParser.chapters(it).size.takeIf { size -> size > 0 } ?: WebsiteParser.pages(it).size
        }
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
        val document = loadPath(chapter.url) { WebsiteParser.pages(it).size }
        return WebsiteParser.pages(document).mapIndexed { index, image -> Page(index, document.location(), image) }
    }

    private fun HttpUrl.origin(): String = newBuilder().encodedPath("/").query(null).fragment(null).build().toString()
        .removeSuffix("/")

    private companion object {
        val BROWSER_ONLY_CODES = setOf(403, 503)
    }
}
