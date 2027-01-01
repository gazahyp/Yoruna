package eu.kanade.tachiyomi.ui.journal

import tachiyomi.domain.chapter.model.Chapter

/** How far the user is in a comic. The same chapter of several groups counts once. */
data class ComicProgress(val total: Int, val left: Int, val isStarted: Boolean) {

    val fraction: Float get() = if (total == 0) 0f else (total - left).toFloat() / total

    companion object {
        /** Which of all chapters each one is, by its id, from the first to the last. */
        fun positions(chapters: List<Chapter>): Map<Long, Int> {
            val groups = chapters.groupBy { if (it.isRecognizedNumber) it.chapterNumber else "id${it.id}" }.values
            // Sources list the newest chapter first
            val order = if (chapters.all { it.isRecognizedNumber }) {
                groups.sortedBy { it.first().chapterNumber }
            } else {
                groups.sortedByDescending { same -> same.maxOf { it.sourceOrder } }
            }
            return order.flatMapIndexed { index, same -> same.map { it.id to index + 1 } }.toMap()
        }

        fun of(chapters: List<Chapter>): ComicProgress {
            val groups = chapters.groupBy { if (it.isRecognizedNumber) it.chapterNumber else "id${it.id}" }
            return ComicProgress(
                total = groups.size,
                left = groups.values.count { same -> same.none { it.read } },
                isStarted = chapters.any { it.read || it.lastPageRead > 0 },
            )
        }
    }
}
