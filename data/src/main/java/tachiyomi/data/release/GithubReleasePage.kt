package tachiyomi.data.release

/**
 * Reads the public pages of a release. GitHub answers only 60 API requests per hour for one address, and phones on
 * mobile data share their address with many others. These pages have no such limit.
 */
object GithubReleasePage {

    /** "https://github.com/a/b/releases/tag/v1.2.3" to "v1.2.3", or null when it is another page. */
    fun tag(url: String): String? =
        url.substringAfter("/releases/tag/", "").substringBefore('?').substringBefore('#').ifEmpty { null }

    /** The files of a release, from the part of its page that lists them. */
    fun assets(html: String, repository: String): List<GitHubAsset> {
        return Regex("href=\"(/${Regex.escape(repository)}/releases/download/[^\"]+)\"", RegexOption.IGNORE_CASE)
            .findAll(html)
            .map { it.groupValues[1] }
            .distinct()
            .map { GitHubAsset(name = it.substringAfterLast('/'), downloadLink = "https://github.com$it") }
            .toList()
    }

    /** The notes of the release [tag] from the news feed, as simple Markdown. Empty when they are not there. */
    fun notes(feed: String, tag: String): String {
        val entry = feed.split("<entry>").drop(1).find { "/releases/tag/$tag\"" in it } ?: return ""
        val html = Regex("<content[^>]*>(.*?)</content>", RegexOption.DOT_MATCHES_ALL).find(entry)?.groupValues?.get(1)
            ?: return ""
        return unescape(html)
            .replace(Regex("<h([1-6])[^>]*>")) { "\n" + "#".repeat(it.groupValues[1].toInt()) + " " }
            .replace(Regex("<li[^>]*>"), "\n- ")
            .replace(Regex("<br\\s*/?>|</p>|</h[1-6]>|</[uo]l>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .let(::unescape)
            .lines()
            .joinToString("\n") { it.trim() }
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    private fun unescape(text: String): String = text
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&amp;", "&")
}
