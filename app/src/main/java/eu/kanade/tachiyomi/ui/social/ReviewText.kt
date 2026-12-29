package eu.kanade.tachiyomi.ui.social

import org.jsoup.parser.Parser

/** Reviews hold codes for a website. This leaves only what a reader wants to see. */
object ReviewText {

    /** Stands for words that would spoil the story. */
    const val HIDDEN = "\u2592\u2592\u2592"

    fun plain(raw: String): String = Parser.unescapeEntities(raw.replace("\r", ""), false)
        .replace(SPOILER, HIDDEN)
        .replace(BREAK, "\n")
        .replace(PICTURE, "")
        .replace(QUOTE, "")
        .replace(LINK, "$1")
        .replace(CODE, "")
        .replace(TAG, "")
        .replace(LINE_START, "")
        .replace(STRONG, "$2")
        .replace(Regex("""[ \t]+\n"""), "\n")
        .replace(Regex("""\n{3,}"""), "\n\n")
        .trim()

    private val SPOILER = Regex(
        """\[spoiler[^\]]*\].*?\[/spoiler\]|<spoiler>.*?</spoiler>|\|\|.+?\|\||>!.+?!<|~!.+?!~""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val BREAK = Regex("""<br\s*/?>|</p>""", RegexOption.IGNORE_CASE)
    private val PICTURE = Regex("""\[img[^\]]*\].*?\[/img\]|!\[[^\]]*\]\([^)]*\)""", RegexOption.IGNORE_CASE)
    private val QUOTE = Regex(
        """\[quote[^\]]*\].*?\[/quote\]""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val LINK = Regex("""\[([^\]]+)\]\(https?://[^)]*\)""")

    /** "[b]" and such, but not "[as of chapter 12]". */
    private val CODE = Regex(
        """\[/?(b|i|u|s|url|color|size|quote|spoiler|center|left|right|list|\*|code|hr)(=[^\]]*)?\]""",
        RegexOption.IGNORE_CASE,
    )
    private val TAG = Regex("""</?[a-z][^>]{0,200}>""", RegexOption.IGNORE_CASE)
    private val LINE_START = Regex("""^[ \t]*(>+|#{1,6}(?=\s))[ \t]*""", RegexOption.MULTILINE)
    private val STRONG = Regex("""(\*\*\*|\*\*|__|\*)(?=\S)(.+?)(?<=\S)\1""")
}
