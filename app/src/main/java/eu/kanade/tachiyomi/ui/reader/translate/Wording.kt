package eu.kanade.tachiyomi.ui.reader.translate

/** Makes translations sound like people who talk in a comic, and not like a letter from an office. */
object Wording {

    /** @param casual whether people talk like friends do. Someone with a title is still spoken to politely. */
    fun polish(source: String, translation: String, to: String, casual: Boolean = false): String {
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
            text = Phrases.replace(source, text)
            // "Anda" always has a capital letter, so that is no sign of the start of a sentence
            text = text.replace(OWNER_ID) { it.groupValues[1] + if (it.groupValues[2] == "saya") "ku" else "mu" }
                .replace(YOU_INSIDE_ID, "kamu")
                .replace(YOU_ID) { it.value.replaceCaseOf("kamu") }
                .replace(I_ID) { it.value.replaceCaseOf("aku") }
                .replace(QUESTION_ID) { it.groupValues[1].replaceCaseOf(it.value.first()) }
                .replace(STIFF_ID) { match -> match.value.replaceCaseOf(SPOKEN_ID.getValue(match.value.lowercase())) }
            text = looseLetter(source, text)
            // A surprised "eh?" is taken for a greeting
            if (EH.containsMatchIn(source)) text = text.replace(HI_ID) { it.value.replaceCaseOf("hah") }
            if (OLDER_KO.containsMatchIn(source) ||
                OLDER_JA.containsMatchIn(source)
            ) {
                text = text.replace(BROTHER_ID) { it.value.replaceCaseOf("kak") }
            }
            text = SMOOTH_ID.fold(text) { result, (stiff, natural) ->
                result.replace(stiff) { match ->
                    val word = natural.replace(GROUP) { match.groupValues[it.value.drop(1).toInt()] }
                    if (match.value.first().isUpperCase()) word.replaceFirstChar(Char::uppercase) else word
                }
            }
            if (casual && !NOBLE_ID.containsMatchIn(text)) {
                text = CASUAL_ID.fold(text) { result, (word, spoken) ->
                    result.replace(word) { it.value.replaceCaseOf(spoken) }
                }
            }
            text = largeStart(source, text)
        }
        return text
    }

    /** The translator starts short sentences like "aku pulang!" with a small letter. */
    private fun largeStart(source: String, translation: String): String {
        val first = source.firstOrNull { it.isLetter() } ?: return translation
        val isSentence = !first.isLowerCase() && source.trimEnd().last() in SENTENCE_ENDS
        // What goes on from another bubble starts with dots
        if (!isSentence || translation.startsWith('.') || translation.startsWith('…')) return translation
        val start = translation.indexOfFirst { it.isLetter() }
        if (start < 0) return translation
        return translation.replaceRange(start, start + 1, translation[start].uppercase())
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

    private fun String.replaceCaseOf(first: Char): String =
        if (first.isUpperCase()) replaceFirstChar(Char::uppercase) else this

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

    /** "Apakah kamu yakin?" is "Kamu yakin?", but "tidak tahu apakah dia datang" needs the word. */
    private val QUESTION_ID = Regex(
        """(?<!\p{L} |\p{L}, )\bapakah (kamu|kau|kalian|dia|mereka|kita|aku|ini|itu)\b""",
        RegexOption.IGNORE_CASE,
    )
    private const val SENTENCE_ENDS = ".!?…。！？\"”"
    private val GROUP = Regex("""\$\d""")

    /** What a younger one calls an older one in Korean. The translator takes it for a brother or sister. */
    private val OLDER_KO = Regex("""(?<![가-힣])(형|오빠|누나|언니)(?!제)""")

    /** The same in Japanese, but only when it calls someone. "お兄ちゃんが" talks about a brother. */
    private val OLDER_JA = Regex("""(兄|姉|にい|ねえ)(ちゃん|さん|様|貴)?(?=\s*([、,！!？?…。.]|$))""")
    private val BROTHER_ID =
        Regex("""\b(saudaraku|saudariku|saudara laki-laki|saudara perempuan)\b""", RegexOption.IGNORE_CASE)

    /** Words that follow the English ones too closely. */
    private val SMOOTH_ID = listOf(
        """\bapa yang (?:sedang )?(kamu|kau|kalian) lakukan( di sini| di situ| sekarang)?(?=\s*[?!])""" to
            "$1 sedang apa$2",
        """\bseperti yang (?:diharapkan|kuharapkan) dari\b""" to "memang",
        """\bseperti yang (?:diharapkan|kuharapkan)\b""" to "sudah kuduga",
        """\bbukan seseorang yang\b""" to "bukan orang yang",
        """\bmari kita\b""" to "ayo kita",
        """\bmembayar untuk (ini|itu|semua ini)\b""" to "membayar $1",
        """\bhentikan itu(?=\s*([.!?,]|$))""" to "hentikan",
        """\btelah\b""" to "sudah",
        """\bdimana\b""" to "di mana",
        """\bharap (tunggu|berhenti|tenang|hentikan|dengarkan)\b""" to "tolong $1",
        """\blakukan dengan cepat\b""" to "cepat selesaikan",
        """\bdi mana kamu berada\b""" to "kamu di mana",
        """\bapa yang salah dengan(mu| kamu)(?=\s*[?!])""" to "kamu kenapa",
        """\b((?!mereka|memang|menjadi|meski)me\p{L}{3,}|untuk|kepada|dengan|pada|tentang) kamu(?=\s*([.!?,]|$))""" to
            "$1mu",
        """\b((?!mereka|memang|menjadi|meski)me\p{L}{3,}) aku(?=\s*([.!?,]|$))""" to "$1ku",
    ).map { (stiff, natural) -> Regex(stiff, RegexOption.IGNORE_CASE) to natural }

    private val NOBLE_ID =
        Regex("""\b(Yang Mulia|Tuan Muda|Nona Muda|Paduka|Baginda|Pangeran|Putri Mahkota)\b""", RegexOption.IGNORE_CASE)
    private val CASUAL_ID = listOf(
        // A loud "Tidak!" stays as it is
        """(?<=\p{L},? )tidak\b|\btidak(?= \p{L})""" to "nggak",
        """\bhanya\b""" to "cuma",
        """\bbagaimana\b(?! pun)""" to "gimana",
        """\bingin\b""" to "mau",
        """\bseperti itu\b""" to "kayak gitu",
        """\bseperti ini\b""" to "kayak gini",
        """(?<=\b(aku|kamu|dia|kita|kami) )sedang(?= (me|ber|apa\b))""" to "lagi",
    ).map { (word, spoken) -> Regex(word, RegexOption.IGNORE_CASE) to spoken }
}
