package eu.kanade.tachiyomi.ui.music

/** The words of a song. [LyricLine.time] is only there when the lines know when they are sung. */
data class Lyrics(val lines: List<LyricLine>) {
    val isSynced: Boolean = lines.isNotEmpty() && lines.all { it.time != null }

    /** The line that is sung at [position], in seconds, or -1 before the first one. */
    fun lineAt(position: Double): Int {
        if (!isSynced) return -1
        return lines.indexOfLast { it.time!! <= position }
    }

    companion object {
        private val STAMP = """\[(\d{1,3}):(\d{1,2}(?:[.:]\d{1,3})?)]""".toRegex()
        private val OFFSET = """\[offset:\s*([+-]?\d+)\s*]""".toRegex(RegexOption.IGNORE_CASE)
        private const val PAUSE = "♪"

        /** Reads the LRC format: every line starts with one or more times such as `[01:23.45]`. */
        fun parseSynced(text: String): Lyrics? {
            // A positive offset shows the words earlier
            val offset = OFFSET.find(text)?.groupValues?.get(1)?.toDoubleOrNull()?.div(1000) ?: 0.0
            val lines = text.lines().flatMap { line ->
                val stamps = STAMP.findAll(line).toList()
                val words = line.replace(STAMP, "").trim().ifEmpty { PAUSE }
                stamps.map {
                    val (minutes, seconds) = it.destructured
                    val time = minutes.toInt() * 60 + seconds.replace(':', '.').toDouble() - offset
                    LyricLine(words, time.coerceAtLeast(0.0))
                }
            }
            return lines.sortedBy { it.time }.takeIf { it.isNotEmpty() }?.let(::Lyrics)
        }

        fun parsePlain(text: String): Lyrics? {
            val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { LyricLine(it) }
            return lines.takeIf { it.isNotEmpty() }?.let(::Lyrics)
        }
    }
}

data class LyricLine(val text: String, val time: Double? = null)

sealed interface LyricsState {
    data object Loading : LyricsState
    data object None : LyricsState
    data object Failed : LyricsState
    data class Ready(val lyrics: Lyrics) : LyricsState
}
