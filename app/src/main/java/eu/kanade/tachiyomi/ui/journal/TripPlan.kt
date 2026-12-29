package eu.kanade.tachiyomi.ui.journal

/** Which chapters to take along so that they last for a whole trip. */
object TripPlan {

    /**
     * @param ready how many of the next unread chapters are on the phone already.
     * @param missing the ids of the ones after them that can be downloaded, in the order of reading.
     */
    data class Comic(val mangaId: Long, val chapterMillis: Long, val ready: Int, val missing: List<Long>)

    /**
     * Goes around the comics and takes one chapter of each until the time is full. What is on the phone already counts.
     *
     * @return the chapters to download, by comic. All are in here, also those that need none.
     */
    fun of(comics: List<Comic>, millis: Long): Map<Long, List<Long>> {
        val taken = comics.associate { it.mangaId to mutableListOf<Long>() }
        var left = millis - comics.sumOf { it.ready * it.chapterMillis }
        var round = 0
        while (left > 0 && comics.any { round < it.missing.size }) {
            for (comic in comics) {
                val chapter = comic.missing.getOrNull(round) ?: continue
                if (left <= 0) break
                taken.getValue(comic.mangaId) += chapter
                left -= comic.chapterMillis
            }
            round++
        }
        return taken
    }

    /** How long everything lasts, with [plan]. */
    fun millis(comics: List<Comic>, plan: Map<Long, List<Long>>): Long {
        return comics.sumOf { (it.ready + plan[it.mangaId].orEmpty().size) * it.chapterMillis }
    }
}
