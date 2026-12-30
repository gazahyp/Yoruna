package eu.kanade.tachiyomi.ui.reader.setting

/** Opens comics in the reading mode that suits their genre, which for many sources is also the kind of comic. */
internal object GenreModes {

    /** Flags of the reading modes. The ones that scroll down are for comics that were drawn that way. */
    val DEFAULT: Map<String, Int> = mapOf("Manga" to ReadingMode.DEFAULT.flagValue) +
        listOf("Manhwa", "Manhua", "Webtoon", "Long Strip").associateWith { ReadingMode.WEBTOON.flagValue }

    /** Genres that tell what kind of comic it is, whatever its source is called. */
    private val KINDS = (DEFAULT.keys + listOf("Comic", "Doujinshi")).map(::normalize).toSet()

    /** Enough to be part of the name of a source only on purpose. Manga is in most of them. */
    private const val MIN_LENGTH_IN_NAME = 6

    /**
     * Returns the genre in [modes] that decides how to read a comic with these [genres], or null.
     *
     * @param sourceName decides when the genres don't tell what kind of comic it is.
     */
    fun find(modes: Map<String, Int>, genres: List<String>?, sourceName: String?): String? {
        val known = genres.orEmpty().map(::normalize)
        // Some sources have manga as a genre of everything
        val candidates = modes.keys.sortedBy { normalize(it) == "manga" }
        candidates.find { normalize(it) in known }?.let { return it }
        if (sourceName == null || known.any { it in KINDS }) return null

        val name = normalize(sourceName)
        return candidates.find { normalize(it).run { length >= MIN_LENGTH_IN_NAME && this in name } }
    }

    /** Returns the flag of the mode for a comic that [genre] was found for, where [default] is used without one. */
    fun modeFor(modes: Map<String, Int>, genre: String?, default: Int): Int {
        val mode = modes[genre] ?: return default
        return when {
            mode == ReadingMode.DEFAULT.flagValue -> default
            // Scrolling down with gaps between the pages is as good, unless the user wants something else
            modes == DEFAULT && isStrip(mode) && isStrip(default) -> default
            else -> mode
        }
    }

    /** Adds [genre] at the start, unless it is there already. */
    fun add(modes: Map<String, Int>, genre: String): Map<String, Int> {
        val name = normalize(genre)
        if (name.isEmpty() || modes.keys.any { normalize(it) == name }) return modes
        return mapOf(genre.trim() to ReadingMode.DEFAULT.flagValue) + modes
    }

    private fun isStrip(mode: Int) = ReadingMode.fromPreference(mode).type == ReadingMode.ViewerType.Webtoon

    /** The same for "Long Strip", "long-strip" and "Longstrips". */
    private fun normalize(name: String) = name.lowercase().filter(Char::isLetterOrDigit).removeSuffix("s")
}
