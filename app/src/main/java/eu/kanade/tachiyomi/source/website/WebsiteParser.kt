package eu.kanade.tachiyomi.source.website

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.select.Elements

/**
 * Finds titles, chapters and pages in sites nobody wrote an extension for, going by how most of them are built:
 * a cover links to a title, a title links to numbered chapters, and a chapter is a run of images.
 */
object WebsiteParser {

    data class Title(val path: String, val name: String, val cover: String?)
    data class Details(val name: String?, val cover: String?, val description: String?, val genres: List<String>)
    data class Chapter(val path: String, val name: String)

    private val chapterRegex =
        Regex("""(?:^|[^a-z])(?:chapter|chap|ch|bab|episode|eps|ep|issue)[\s._\-#:]*\d+""", RegexOption.IGNORE_CASE)
    private val numberSignRegex = Regex("""^#\s*\d+""")
    private val numberRegex = Regex("""\d+(?:[.\-]\d+)?""")
    private val dateRegex = Regex(
        """\s+(?:\d{1,4}[/.\-]\d{1,2}[/.\-]\d{2,4}|\d+ \w+ (?:ago|yang lalu|lalu))$""",
        RegexOption.IGNORE_CASE,
    )
    private val decorationRegex =
        Regex("""logo|avatar|gravatar|banner|favicon|sprite|spinner|loading|icon""", RegexOption.IGNORE_CASE)
    private val imageUrlRegex = Regex("""\.(?:jpe?g|png|webp|avif|gif)(?:\?|$)""", RegexOption.IGNORE_CASE)
    private val scriptImageRegex =
        Regex("""["'](https?:[^"'\s]+?\.(?:jpe?g|png|webp|avif)(?:\?[^"'\s]*)?)["']""", RegexOption.IGNORE_CASE)

    /** Pages every site has that are never a title. */
    private val otherSections = setOf(
        "about", "account", "artist", "artists", "author", "authors", "blog", "bookmark", "bookmarks", "categories",
        "category", "contact", "dmca", "faq", "feed", "genre", "genres", "login", "page", "privacy", "privacy-policy",
        "register", "search", "shop", "signup", "tag", "tags", "terms", "user", "users", "wp-login.php",
    )
    private const val PAGE_FRAME = "header, nav, footer, aside, [id*=comment], [class*=comment]"
    private const val HEADINGS = "h1, h2, h3, h4, h5, h6"
    private const val LABELS = "[class*=title], [class*=name]"

    fun titles(document: Document): List<Title> {
        val here = document.location().toHttpUrlOrNull()
        return document.select("a[href]")
            .filter { it.closest(PAGE_FRAME) == null }
            .groupBy { it.siteUrl("href") }
            .mapNotNull { (url, links) ->
                if (url == null || url.encodedPath == "/" || url.path() == here?.path()) return@mapNotNull null
                if (url.pathSegments.any { it.lowercase() in otherSections }) return@mapNotNull null
                if (imageUrlRegex.containsMatchIn(url.encodedPath) || url.isChapter()) return@mapNotNull null
                val image = links.firstNotNullOfOrNull { link ->
                    link.select("img").firstOrNull { it.imageUrl() != null && !it.isDecoration() }
                } ?: return@mapNotNull null
                val name = titleName(links, image) ?: return@mapNotNull null
                Title(url.path(), name, image.imageUrl())
            }
    }

    private fun titleName(links: List<Element>, image: Element): String? {
        val headings = links.flatMap { link ->
            if (link.closest(HEADINGS) != null) listOf(link.text()) else link.select(HEADINGS).eachText()
        }
        val labels = links.flatMap { link ->
            // The innermost ones, since wrappers hold the genre and the number of readers too
            link.select(LABELS).filter { it != link && it.select(LABELS).size == 1 }.map { it.text() }
        }
        return (headings + labels + links.map { it.attr("title") } + image.attr("alt") + links.map { it.text() })
            .map { it.trim() }
            .firstOrNull { it.length > 1 && !isChapterName(it) }
    }

    /**
     * Where the titles are when [document] is only the front door of a site, such as example.com for v8.example.net.
     */
    fun portalTarget(document: Document): String? {
        val here = document.location().toHttpUrlOrNull() ?: return null
        val name = here.siteName() ?: return null
        return document.select("a[href]")
            .filter { it.closest(PAGE_FRAME) == null && it.selectFirst("img") != null }
            .mapNotNull { it.absUrl("href").toHttpUrlOrNull() }
            .filter { it.host != here.host && it.siteName() == name && it.encodedPath != "/" }
            .distinct()
            .groupBy { it.host }
            .values
            .maxByOrNull { it.size }
            ?.takeIf { it.size >= MIN_PORTAL_TITLES }
            ?.first()
            ?.resolve("/")
            ?.toString()
    }

    /** "example" for both v8.example.net and example.com. */
    private fun HttpUrl.siteName(): String? {
        return host.split('.').let { it.getOrNull(it.size - 2) }?.takeIf { it.length > MIN_SLUG_LENGTH }
    }

    /** The address of the page after this one, when it's a list with more pages. */
    fun nextPage(document: Document): String? {
        return document.select("a[rel~=next], link[rel=next], a.next, .next > a, a.nextpostslink, a[aria-label=Next]")
            .firstNotNullOfOrNull { it.siteUrl("href") }
            ?.takeIf { it.path() != document.location().toHttpUrlOrNull()?.path() }
            ?.toString()
    }

    /** The address that searches for [query], or null when the site has no search box. */
    fun searchUrl(document: Document, query: String): String? {
        document.select("form").forEach { form ->
            if (form.attr("method").equals("post", ignoreCase = true)) return@forEach
            val field = form.selectFirst(
                "input[type=search][name], input[name=s], input[name=q], input[name=query], input[name=keyword], " +
                    "input[name=search]",
            ) ?: return@forEach
            val action = form.absUrl("action").ifEmpty { document.location() }.toHttpUrlOrNull() ?: return@forEach
            return action.newBuilder()
                .apply {
                    form.select("input[type=hidden][name]").forEach {
                        setQueryParameter(it.attr("name"), it.attr("value"))
                    }
                }
                .setQueryParameter(field.attr("name"), query)
                .build()
                .toString()
        }
        return null
    }

    fun details(document: Document): Details {
        return Details(
            name = document.select("h1").eachText().firstOrNull { it.isNotBlank() }
                ?: document.meta("og:title")
                ?: document.title().ifBlank { null },
            cover = document.metaImage("og:image")
                ?: document.select("img").firstOrNull { !it.isDecoration() && it.closest(PAGE_FRAME) == null }
                    ?.imageUrl(),
            description = document.meta("og:description") ?: document.meta("description"),
            genres = document.select("a[href*=/genre/], a[href*=/genres/], a[rel=tag]")
                .filter { it.closest(PAGE_FRAME) == null }
                .eachTextDistinct()
                .take(MAX_GENRES),
        )
    }

    /** Addresses of the icons of the site, the best one first. */
    fun icons(document: Document): List<String> {
        return document.select("link[rel~=(?i)^(shortcut )?icon$], link[rel^=apple-touch-icon]")
            .filterNot { it.attr("type").contains("svg") || it.attr("href").substringBefore('?').endsWith(".svg") }
            .sortedByDescending { link ->
                val size = numberRegex.find(link.attr("sizes"))?.value?.toIntOrNull()
                // The ones for a home screen are large
                size ?: if (link.attr("rel").startsWith("apple")) LARGE_ICON else 0
            }
            .map { it.absUrl("href") }
            .filter { it.startsWith("http") }
            .distinct()
    }

    /** Newest first. */
    fun chapters(document: Document): List<Chapter> {
        val here = document.location().toHttpUrlOrNull()
        val found = document.select("a[href]")
            .filter { it.closest(PAGE_FRAME) == null }
            .groupBy { it.siteUrl("href") }
            .mapNotNull { (url, links) ->
                if (url == null || url.path() == here?.path()) return@mapNotNull null
                val names = links.flatMap { listOf(it.text(), it.attr("title")) + it.select("img").eachAttr("alt") }
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                val name = names.firstOrNull(::isChapterName)
                if (name == null && !url.isChapter()) return@mapNotNull null
                // Buttons such as "Read first" say nothing about which chapter it is
                Chapter(
                    url.path(),
                    name?.withoutDate() ?: chapterNameFromUrl(url) ?: names.firstOrNull() ?: return@mapNotNull null,
                )
            }
        // Side lists show chapters of other titles. The ones of this title mostly share its address.
        val slug = here?.pathSegments?.lastOrNull { it.isNotEmpty() }?.substringBeforeLast(".html").orEmpty()
        val chapters = found.filter { slug.length >= MIN_SLUG_LENGTH && slug in it.path }.ifEmpty { found }

        val first = chapters.firstNotNullOfOrNull { it.number() } ?: return chapters
        val last = chapters.asReversed().firstNotNullOf { it.number() }
        return if (first < last) chapters.reversed() else chapters
    }

    private fun String.withoutDate(): String = replace(dateRegex, "").ifBlank { this }

    private fun chapterNameFromUrl(url: HttpUrl): String? {
        return url.pathSegments.lastOrNull { it.isNotEmpty() }
            ?.substringBeforeLast(".html")
            ?.split('-', '_')
            ?.filter { it.isNotEmpty() }
            ?.joinToString(" ")
            ?.replaceFirstChar(Char::uppercase)
    }

    private fun Chapter.number(): Double? {
        val part = chapterRegex.find(name)?.value ?: numberSignRegex.find(name)?.value ?: chapterRegex.find(path)?.value
        return part?.let(numberRegex::find)?.value?.replace('-', '.')?.toDoubleOrNull()
    }

    /** Addresses of the images to read, in order. */
    fun pages(document: Document): List<String> {
        val images = document.select("img")
            .filter { it.closest(PAGE_FRAME) == null && !it.isDecoration() && !it.isSmall() }
            .filter { it.imageUrl() != null }
        // An image that links elsewhere is mostly an ad or another title
        val unlinked = images.filter { image ->
            val link = image.closest("a[href]") ?: return@filter true
            imageUrlRegex.containsMatchIn(link.attr("href"))
        }
        val inScripts = scriptImages(document)
        val shown = largestRun(unlinked)
        return when {
            shown.size > 1 && shown.size >= inScripts.size -> shown
            inScripts.size > 1 -> inScripts
            else -> shown.ifEmpty { largestRun(images).take(1) }
        }
    }

    /** Pages of a chapter sit together, each at most a few wrappers deep. */
    private fun largestRun(images: List<Element>): List<String> {
        return images.groupBy { image ->
            image.parents().take(MAX_WRAPPERS).firstOrNull { it.select("img").size > 1 } ?: image.parent()
        }
            .values
            .map { run -> run.mapNotNull { it.imageUrl() }.distinct() }
            .maxByOrNull { it.size }
            .orEmpty()
    }

    /** Many readers only put the pages in a script. */
    private fun scriptImages(document: Document): List<String> {
        return document.select("script")
            .map { script ->
                scriptImageRegex.findAll(script.data().replace("\\/", "/"))
                    .map { it.groupValues[1] }
                    .filterNot(decorationRegex::containsMatchIn)
                    .distinct()
                    .toList()
                    .let(::sameFolder)
            }
            .maxByOrNull { it.size }
            .orEmpty()
    }

    /** Leaves out the covers and logos a script lists next to the pages. */
    private fun sameFolder(images: List<String>): List<String> {
        val largest = images.groupBy { it.substringBeforeLast('/') }.values.maxByOrNull { it.size }.orEmpty()
        return if (largest.size * 2 > images.size) largest else images
    }

    private fun isChapterName(text: String): Boolean {
        return chapterRegex.containsMatchIn(text) || numberSignRegex.containsMatchIn(text)
    }

    private fun HttpUrl.isChapter(): Boolean = chapterRegex.containsMatchIn(encodedPath)

    private fun HttpUrl.path(): String = encodedPath + encodedQuery?.let { "?$it" }.orEmpty()

    /** The address in [attribute] when it's on the same site. */
    private fun Element.siteUrl(attribute: String): HttpUrl? {
        val url = absUrl(attribute).toHttpUrlOrNull() ?: return null
        val site = ownerDocument()?.location()?.toHttpUrlOrNull() ?: return null
        if (url.host.removePrefix("www.") != site.host.removePrefix("www.")) return null
        return url.newBuilder().fragment(null).build()
    }

    /** Images often load late, with the real address in another attribute. */
    private fun Element.imageUrl(): String? {
        val lazy = listOf("data-src", "data-lazy-src", "data-original", "data-url", "data-cfsrc")
            .firstOrNull { attr(it).isNotBlank() }
        val attribute = lazy ?: "src"
        attr(attribute, attr(attribute).trim())
        val url = absUrl(attribute).ifEmpty {
            attr("abs:srcset").ifEmpty { attr("srcset") }.split(',').last().trim().substringBefore(' ')
        }
        return url.takeIf { it.startsWith("http") }
    }

    private fun Element.isDecoration(): Boolean {
        val file = imageUrl()?.substringBefore('?')?.substringAfterLast('/').orEmpty()
        return decorationRegex.containsMatchIn(file) || decorationRegex.containsMatchIn(className())
    }

    private fun Element.isSmall(): Boolean {
        return listOf("width", "height").any { (attr(it).toIntOrNull() ?: Int.MAX_VALUE) < MIN_PAGE_SIZE }
    }

    private fun Document.meta(name: String): String? {
        return selectFirst("meta[property=$name], meta[name=$name]")?.attr("content")?.trim()?.ifEmpty { null }
    }

    private fun Document.metaImage(name: String): String? {
        return selectFirst("meta[property=$name], meta[name=$name]")?.absUrl("content")?.ifEmpty { null }
    }

    private fun List<Element>.eachTextDistinct(): List<String> {
        return Elements(this).eachText().map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    private const val MIN_PORTAL_TITLES = 3
    private const val LARGE_ICON = 180
    private const val MAX_GENRES = 15
    private const val MIN_SLUG_LENGTH = 4
    private const val MAX_WRAPPERS = 4
    private const val MIN_PAGE_SIZE = 150
}
