package eu.kanade.tachiyomi.ui.reader.translate

import java.lang.Character.UnicodeScript

/** Names and terms that the user wants to see in their own way. Capital letters make no difference when they are found. */
class Glossary(entries: List<Entry>) {

    /** @property translation what stands in the translation. The same as [word] for a name that stays as it is. */
    data class Entry(val word: String, val translation: String)

    private val translations = entries.associate { it.word.lowercase() to it.translation }

    // "Dark Lord" goes before "Dark"
    private val pattern = entries.map { it.word }.sortedByDescending { it.length }
        .joinToString("|") { Regex.escape(it) }
        .takeIf { it.isNotEmpty() }
        ?.toRegex(RegexOption.IGNORE_CASE)

    fun isIn(text: String): Boolean = pattern != null && find(text).any()

    /** The [text] with the translations in the place of the words. */
    fun replace(text: String): String = change(text, translate = { it }, keep = { it })

    /** The same as HTML in which the translator must leave these words alone. */
    fun mark(text: String): String = change(
        text = text,
        translate = { """<span translate="no">${escape(it)}</span>""" },
        keep = { escape(it).replace("\n", "<br>") },
    )

    private fun change(text: String, translate: (String) -> String, keep: (String) -> String): String = buildString {
        var end = 0
        find(text).forEach { match ->
            append(keep(text.substring(end, match.range.first)))
            append(translate(translations[match.value.lowercase()] ?: match.value))
            end = match.range.last + 1
        }
        append(keep(text.substring(end)))
    }

    private fun find(text: String): Sequence<MatchResult> = pattern?.findAll(text).orEmpty().filter { match ->
        val (first, last) = match.range.first to match.range.last
        !isInsideWord(text.getOrNull(first - 1), text[first]) && !isInsideWord(text[last], text.getOrNull(last + 1))
    }

    /** Asian words have no spaces between them, so they can start anywhere. */
    private fun isInsideWord(one: Char?, next: Char?) =
        one != null && next != null && one.hasSpacesAround() && next.hasSpacesAround()

    private fun Char.hasSpacesAround() = isDigit() || (isLetter() && UnicodeScript.of(code) !in WITHOUT_SPACES)

    companion object {
        private val WITHOUT_SPACES = setOf(
            UnicodeScript.HAN,
            UnicodeScript.HIRAGANA,
            UnicodeScript.KATAKANA,
            // Words have spaces here, but the endings are written right after a name
            UnicodeScript.HANGUL,
        )
        private val NEW_LINE = Regex("""\s*<br\s*/?>\s*""")
        private val TAG = Regex("""<[^>]*>""")

        // A space gets between the end of a marked word and what follows
        private val LOOSE_END = Regex("""</span>\s+(?=[,.!?…:;)]|['’]s\b|-\p{L})""")

        /** One word for each line, as in "Shadow = Bayangan". A line with only a word leaves it as it is. */
        fun parse(text: String): List<Entry> = text.lines().mapNotNull { line ->
            val word = line.substringBefore('=').trim()
            val translation = line.substringAfter('=', "").trim()
            if (word.isEmpty()) null else Entry(word, translation.ifEmpty { word })
        }

        fun format(entries: List<Entry>): String = entries.joinToString("\n") { (word, translation) ->
            if (word == translation) word else "$word = $translation"
        }

        /** Adds an entry, or changes the one with the same word. */
        fun with(entries: List<Entry>, word: String, translation: String): List<Entry> {
            val new = parse("${tidy(word)}=${tidy(translation)}").firstOrNull() ?: return entries
            return entries.filterNot { it.word.equals(new.word, ignoreCase = true) } + new
        }

        private fun tidy(text: String) = text.replace(Regex("""[=\s]+"""), " ").trim()

        /** Makes text out of what the translator made of [mark]. */
        fun unmark(html: String): String = html.replace(NEW_LINE, "\n")
            .replace(LOOSE_END, "</span>")
            .replace(TAG, "")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&amp;", "&")

        private fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    }
}
