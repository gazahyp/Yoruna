package eu.kanade.tachiyomi.ui.reader.translate

/** Spoken English, written out for the translator on the phone, which only learned the words of books. */
object Slang {

    fun expand(text: String): String {
        val spoken = text.replace('’', '\'').replace(STUTTER) { match ->
            match.groupValues[2].let {
                if (match.value.first().isUpperCase()) it.replaceFirstChar(Char::uppercase) else it
            }
        }
        return WORDS.entries.fold(spoken) { result, (word, written) ->
            result.replace(word) { match ->
                if (match.value.first { it.isLetter() }.isUpperCase()) {
                    written.replaceFirstChar { it.uppercase() }
                } else {
                    written
                }
            }
        }
    }

    /** Every sentence by itself, because the phone forgets the second half of a long text. */
    fun sentences(text: String): List<String> = text.split(SENTENCE_END).filter { it.isNotBlank() }

    private val STUTTER = Regex("""(?<![\p{L}'])(\p{L}|[wtsc]h)-(?:\1-)*(\1\p{L}*)""", RegexOption.IGNORE_CASE)
    private val SENTENCE_END = Regex("""(?<=[.!?]["')]?)\s+(?=["'(]?\p{Lu})""")

    private val WORDS = mapOf(
        "gonna" to "going to",
        "wanna" to "want to",
        "gotta" to "have to",
        "gimme" to "give me",
        "lemme" to "let me",
        "kinda" to "kind of",
        "sorta" to "sort of",
        "dunno" to "don't know",
        "outta" to "out of",
        "c'mon" to "come on",
        "y'all" to "you all",
        "ya" to "you",
        "yer" to "your",
        "'em" to "them",
        "'cause" to "because",
        "cuz" to "because",
        "coz" to "because",
        "ain't" to "isn't",
        "nothin'" to "nothing",
        "somethin'" to "something",
    ).mapKeys { (word, _) -> Regex("""(?<![\p{L}\d'])${Regex.escape(word)}(?![\p{L}\d'])""", RegexOption.IGNORE_CASE) }
}
