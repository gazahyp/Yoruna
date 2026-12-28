package eu.kanade.tachiyomi.ui.reader.translate

import java.lang.Character.UnicodeScript

/** The letters that can be read from a page. */
enum class Script(val hasSpaces: Boolean, val hasColumns: Boolean) {
    LATIN(true, false),
    JAPANESE(false, true),
    KOREAN(true, false),
    CHINESE(false, true),
}

/** Thrown for comics in letters that the phone cannot read. */
class UnreadableLanguageException(language: String) : Exception("Cannot read the letters of $language")

object ComicLanguage {

    /** Without a language there is only guessing, so these say nothing. */
    private val UNKNOWN = setOf("", "all", "other", "multi", "und")

    /** Read as Latin letters, these would only give nonsense. */
    private val UNREADABLE = setOf(
        "ru", "uk", "bg", "be", "sr", "mk", "kk", "ky", "mn", "ar", "fa", "ur", "ps", "he", "iw", "th", "el", "ka",
        "hy", "my", "km", "lo", "hi", "mr", "ne", "bn", "ta", "te", "kn", "ml", "gu", "pa", "si", "am",
    )

    private val TAG = Regex("""^\[([a-z]{2,3})(-[a-zA-Z]+)?]""")

    /**
     * The first language that is known.
     *
     * @param chosen by the user.
     * @param group name of the translators. Sources with many languages put the one of the chapter in front of it, such
     * as "[ko] Name".
     * @param source language of the source.
     */
    fun find(chosen: String, group: String?, source: String?): String? {
        val tag = group?.let(TAG::find)?.let { it.groupValues[1] + it.groupValues[2] }
        return listOf(chosen, tag, source).firstOrNull { it != null && it.lowercase() !in UNKNOWN }?.lowercase()
    }

    fun isReadable(language: String): Boolean = language.substringBefore('-') !in UNREADABLE

    /** @throws UnreadableLanguageException when no letters can be read. */
    fun scriptOf(language: String): Script = when (val base = language.substringBefore('-')) {
        "ja" -> Script.JAPANESE
        "ko" -> Script.KOREAN
        "zh" -> Script.CHINESE
        in UNREADABLE -> throw UnreadableLanguageException(base)
        else -> Script.LATIN
    }

    /**
     * How much [text] speaks for [script]. The readers of Japanese and Chinese both know Chinese characters, but only
     * Japanese has kana between them. Scribbles are mostly read as Latin letters, so the others count double.
     */
    fun score(script: Script, text: String): Int {
        val scripts = text.filter { it.isLetter() }.map { UnicodeScript.of(it.code) }
        val han = scripts.count { it == UnicodeScript.HAN }
        return when (script) {
            Script.LATIN -> scripts.count { it == UnicodeScript.LATIN }
            Script.KOREAN -> scripts.count { it == UnicodeScript.HANGUL } * 2
            Script.CHINESE -> han * 2
            Script.JAPANESE -> {
                val kana = scripts.count { it == UnicodeScript.HIRAGANA || it == UnicodeScript.KATAKANA }
                if (kana * 8 >= han) (kana + han) * 2 else 0
            }
        }
    }
}
