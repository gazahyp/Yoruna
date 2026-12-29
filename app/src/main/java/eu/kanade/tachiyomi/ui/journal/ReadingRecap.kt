package eu.kanade.tachiyomi.ui.journal

/**
 * What was read in a month or a year.
 *
 * @param comics the most read first.
 */
data class ReadingRecap(
    val millis: Long,
    val chapters: Int,
    val days: Int,
    val longestRun: Int,
    val comics: List<JournalEntry>,
) {
    val isEmpty: Boolean get() = comics.isEmpty()

    companion object {
        /**
         * @param days the entries of every day of the period in order, also of the days without any.
         * @param isSecret what others may not see.
         */
        fun of(days: List<List<JournalEntry>>, isSecret: (String) -> Boolean = { false }): ReadingRecap {
            val shown = days.map { day -> day.filterNot { isSecret(it.key) } }
            val comics = shown.flatten()
                .groupBy { it.key }
                .map { (_, entries) ->
                    entries.last().copy(millis = entries.sumOf { it.millis }, chapters = entries.sumOf { it.chapters })
                }
                .sortedWith(compareByDescending<JournalEntry> { it.millis }.thenByDescending { it.chapters })
            var run = 0
            var longest = 0
            shown.forEach { day ->
                run = if (day.isEmpty()) 0 else run + 1
                longest = maxOf(longest, run)
            }
            return ReadingRecap(
                millis = comics.sumOf { it.millis },
                chapters = comics.sumOf { it.chapters },
                days = shown.count { it.isNotEmpty() },
                longestRun = longest,
                comics = comics,
            )
        }
    }
}
