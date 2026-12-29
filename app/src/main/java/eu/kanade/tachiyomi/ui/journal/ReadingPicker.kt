package eu.kanade.tachiyomi.ui.journal

import dev.icerock.moko.resources.StringResource
import tachiyomi.i18n.MR
import kotlin.random.Random

/** @param words parts of genres in the languages that sources use. */
enum class Mood(val title: StringResource, vararg val words: String) {
    Any(MR.strings.mood_any),
    Tense(
        MR.strings.mood_tense,
        "action", "aksi", "adventure", "petualangan", "martial", "thriller", "survival", "murim", "shounen", "monster",
    ),
    Funny(
        MR.strings.mood_funny,
        "comedy",
        "komedi",
        "parody",
        "gag",
        "4-koma",
        "4 koma",
    ),
    Romantic(
        MR.strings.mood_romantic,
        "romance",
        "romantis",
        "romansa",
        "shoujo",
        "josei",
        "harem",
    ),
    Calm(
        MR.strings.mood_calm,
        "slice of life", "iyashikei", "school", "sekolah", "cooking", "memasak", "family", "keluarga", "music",
    ),
    Dark(
        MR.strings.mood_dark,
        "horror", "horor", "mystery", "misteri", "psychological", "psikologis", "tragedy", "tragedi", "supernatural",
        "crime", "gore", "dark",
    ),
    Fantasy(
        MR.strings.mood_fantasy,
        "fantasy", "fantasi", "isekai", "magic", "sihir", "reincarnation", "reinkarnasi", "sci-fi", "sci fi",
    ),
    ;

    fun fits(genres: List<String>?): Boolean {
        return words.isEmpty() || genres.orEmpty().any { genre -> words.any { genre.contains(it, ignoreCase = true) } }
    }
}

/** Finds something to read for the mood and the time that the user has. */
object ReadingPicker {

    /**
     * @param chapterMillis how long one chapter takes.
     * @param unread how many chapters are left.
     */
    data class Candidate<T>(
        val item: T,
        val genres: List<String>?,
        val unread: Long,
        val hasStarted: Boolean,
        val chapterMillis: Long,
    )

    /** @param chapters how many fit in the time. */
    data class Pick<T>(val item: T, val chapters: Int, val minutes: Int)

    /**
     * Started comics come more often than new ones. The choice changes with [random].
     *
     * @param minutes null is as long as the user wants.
     */
    fun <T> pick(
        candidates: List<Candidate<T>>,
        mood: Mood,
        minutes: Int?,
        random: Random,
        count: Int = 3,
    ): List<Pick<T>> {
        return candidates
            .filter { it.unread > 0 && mood.fits(it.genres) }
            // Half a chapter more is fine, twice the time is not
            .filter { minutes == null || it.chapterMillis <= minutes * 60_000L * 3 / 2 }
            .sortedByDescending { random.nextDouble() + if (it.hasStarted) 0.35 else 0.0 }
            .take(count)
            .map { candidate ->
                val fitting = if (minutes == null) candidate.unread else minutes * 60_000L / candidate.chapterMillis
                val chapters = fitting.coerceIn(1, candidate.unread).toInt()
                Pick(candidate.item, chapters, ReadingPace.toMinutes(chapters * candidate.chapterMillis))
            }
    }
}
