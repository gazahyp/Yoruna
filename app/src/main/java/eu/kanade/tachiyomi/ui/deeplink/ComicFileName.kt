package eu.kanade.tachiyomi.ui.deeplink

/**
 * What the name of a comic file tells about it.
 *
 * @param comic the title without the chapter, so that the chapters of a comic end up together.
 * @param chapter the whole name without the file extension.
 */
internal data class ComicFileName(val comic: String, val chapter: String, val extension: String) {

    companion object {
        /** Null if this isn't a comic file. */
        fun of(displayName: String, mimeType: String?): ComicFileName? {
            val ending = displayName.substringAfterLast('.', "").lowercase()
            val isKnown = ending in EXTENSIONS
            val extension = if (isKnown) ending else EXTENSION_OF_TYPE[mimeType?.lowercase()] ?: return null
            val chapter = (if (isKnown) displayName.dropLast(ending.length + 1) else displayName).trim()
            return ComicFileName(comic = titleOf(chapter), chapter = chapter, extension = extension)
        }

        private fun titleOf(name: String): String {
            val words = name.replace('_', ' ').replace(LEADING_GROUPS, "").replace(TRAILING_GROUPS, "").trim()
            var title = CHAPTER_WITH_WORD.find(words)?.groupValues?.get(1) ?: words
            while (true) {
                val shorter = title.replace(NUMBER_AT_END, "")
                // "Chapter 12" says nothing about the comic, so it better stays together
                if (shorter == title || CHAPTER_WORD.matches(shorter.trim())) break
                title = shorter
            }
            return title.trim(' ', '-', '.', ',', ':').ifEmpty { words }.ifEmpty { name }
        }
    }
}

private val EXTENSIONS = setOf("zip", "cbz", "rar", "cbr", "7z", "cb7", "tar", "cbt", "epub", "pdf")

/** For apps that pass on a name without an extension. */
private val EXTENSION_OF_TYPE = mapOf(
    "application/pdf" to "pdf",
    "application/epub+zip" to "epub",
    "application/vnd.comicbook+zip" to "cbz",
    "application/x-cbz" to "cbz",
    "application/zip" to "cbz",
    "application/x-zip-compressed" to "cbz",
    "application/vnd.comicbook-rar" to "cbr",
    "application/x-cbr" to "cbr",
    "application/vnd.rar" to "cbr",
    "application/x-rar-compressed" to "cbr",
    "application/x-cb7" to "cb7",
    "application/x-7z-compressed" to "cb7",
    "application/x-cbt" to "cbt",
)

/** Who scanned it, as in "[Group] Title". */
private val LEADING_GROUPS = Regex("""^(\s*(\[[^\]]*\]|\([^)]*\)))+""")
private val TRAILING_GROUPS = Regex("""(\s*(\[[^\]]*\]|\([^)]*\)))+\s*$""")

private const val CHAPTER_WORDS = "(?:chapter|chap|ch|episode|eps|ep|volume|vol|bab|jilid)"
private val CHAPTER_WORD = Regex(CHAPTER_WORDS, RegexOption.IGNORE_CASE)

/** "Title Chapter 12 - A name", which may go on after the number. */
private val CHAPTER_WITH_WORD = Regex("""^(.*?\S)[\s\-,:.#]+$CHAPTER_WORDS[\s.\-#]*\d.*$""", RegexOption.IGNORE_CASE)

/** "Title 12", "Title v01" and "Title c003". */
private val NUMBER_AT_END = Regex("""[\s\-,:.#]+(?:v|c)?\d+(?:[.\-]\d+)?\s*$""", RegexOption.IGNORE_CASE)
