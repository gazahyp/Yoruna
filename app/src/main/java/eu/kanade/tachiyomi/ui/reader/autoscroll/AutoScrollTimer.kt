package eu.kanade.tachiyomi.ui.reader.autoscroll

import eu.kanade.tachiyomi.ui.reader.model.ChapterTransition
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage

/** When automatic reading stops by itself, for those who fall asleep. */
sealed interface AutoScrollTimer {
    /** @param item what the viewer shows now, a page or a chapter transition. */
    fun isDue(item: Any?, now: Long): Boolean

    /** @param end in milliseconds, on the same clock as `now`. */
    data class After(val minutes: Int, val end: Long) : AutoScrollTimer {
        override fun isDue(item: Any?, now: Long): Boolean = now >= end

        fun minutesLeft(now: Long): Int = ((end - now + 59_999) / 60_000).toInt().coerceAtLeast(1)
    }

    /** @param later the chapters after [chapterId], so that going back a chapter doesn't stop anything. */
    data class EndOfChapter(val chapterId: Long, val later: Set<Long>) : AutoScrollTimer {
        override fun isDue(item: Any?, now: Long): Boolean = when (item) {
            is ReaderPage -> item.chapter.chapter.id in later
            is ChapterTransition -> {
                val from = item.from.chapter.id
                from in later || (item is ChapterTransition.Next && from == chapterId)
            }
            else -> false
        }
    }

    companion object {
        val MINUTES = listOf(15, 30, 60)
    }
}
