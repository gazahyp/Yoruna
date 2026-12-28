package eu.kanade.tachiyomi.ui.reader.translate

/** Makes translations sound like people who talk in a comic, and not like a letter from an office. */
object Wording {

    fun polish(source: String, translation: String, to: String): String {
        // Breathing has no translation, but there is a Spanish word that looks like it
        if (BREATH.matches(source)) return source
        var text = translation.trim()
        // The translator on the phone puts a space before "..." and "?!"
        if (to == "id" || to == "en") text = text.replace(LOOSE_MARK, "")
        if (HONORIFICS.containsMatchIn(source)) {
            // The words for these say nothing about being a man or a woman, but the translator picks one
            text = when (to) {
                "id" -> text.replace(TITLE_ID, "")
                "en" -> text.replace(TITLE_EN, "")
                else -> text
            }
        }
        if (to == "id") {
            // "Anda" always has a capital letter, so that is no sign of the start of a sentence
            text = text.replace(OWNER_ID) { it.groupValues[1] + if (it.groupValues[2] == "saya") "ku" else "mu" }
                .replace(YOU_INSIDE_ID, "kamu")
                .replace(YOU_ID) { it.value.replaceCaseOf("kamu") }
                .replace(I_ID) { it.value.replaceCaseOf("aku") }
                .replace(STIFF_ID) { match -> match.value.replaceCaseOf(SPOKEN_ID.getValue(match.value.lowercase())) }
            text = looseLetter(source, text) // A surprised "eh?" is taken for a greeting
            if (EH.containsMatchIn(source)) text = text.replace(HI_ID) { it.value.replaceCaseOf("hah") }
        }
        return text
    }

    /** The translator writes "peringkatc" for "RANKED C" at times. */
    private fun looseLetter(source: String, translation: String): String {
        val letter = SINGLE_LETTER.findAll(source).map { it.value.uppercase() }.distinct().singleOrNull()
            ?: return translation
        if (Regex("""\b$letter\b""", RegexOption.IGNORE_CASE).containsMatchIn(translation)) return translation
        return translation.replace(Regex("""(?<=\p{L}{4})$letter\b""", RegexOption.IGNORE_CASE), " $letter")
    }

    /** Capital letters stay where they were at the start of a sentence or in a loud word. */
    private fun String.replaceCaseOf(word: String): String = when {
        length > 1 && all { it.isUpperCase() } -> word.uppercase()
        first().isUpperCase() -> word.replaceFirstChar { it.uppercase() }
        else -> word
    }

    private val HONORIFICS = Regex("""씨|さん|[A-Za-z]-(san|ssi)\b""", RegexOption.IGNORE_CASE)
    private val TITLE_ID = Regex("""\b(Tuan|Pak|Bapak|Nona|Nyonya)\s+(?=\p{Lu})""")
    private val TITLE_EN = Regex("""\b(Mr|Mrs|Ms|Miss)\b\.?\s+(?=\p{Lu})""")

    /** Things that belong to someone: "kaki saya" is "kakiku". */
    private val OWNER_ID = Regex(
        """\b(kaki|tangan|mata|kepala|wajah|rambut|tubuh|hati|hidup|nama|rumah|kamar|teman|sahabat|pacar|kekasih|""" +
            """ibu|ayah|kakak|adik|anak|putra|putri|suami|istri|keluarga|senior|guru|murid|mobil|perasaan|pikiran|""" +
            """pekerjaan|impian|masalah|rekomendasi) (saya|Anda)\b(?! (dan|atau)\b)""",
        RegexOption.IGNORE_CASE,
    )
    private val YOU_INSIDE_ID = Regex("""(?<=[\p{L}\d,] )Anda\b""")
    private val YOU_ID = Regex("""\b(Anda|ANDA)\b""")
    private val SPOKEN_ID = mapOf("apakah" to "apa", "mengapa" to "kenapa", "tetapi" to "tapi", "akan tetapi" to "tapi")
    private val STIFF_ID = Regex("""\b(akan tetapi|apakah|mengapa|tetapi)\b""", RegexOption.IGNORE_CASE)

    /** Hardly any Indonesian word ends with these. */
    private val SINGLE_LETTER = Regex("""(?<![\p{L}\p{N}'’-])[CFJQVWXZ](?![\p{L}\p{N}'’-])""", RegexOption.IGNORE_CASE)
    private val LOOSE_MARK = Regex("""\s+(?=(\.\.|[!?,.](\W|$)))""")
    private val BREATH = Regex("""\W*h+a+[hn]+\W*""", RegexOption.IGNORE_CASE)
    private val EH = Regex("""^\W*eh\b""", RegexOption.IGNORE_CASE)
    private val HI_ID = Regex("""\b(Hai|HAI)\b""")
    private val I_ID = Regex("""\b([Ss]aya|SAYA)\b""")
}
