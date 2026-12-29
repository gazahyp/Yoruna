package eu.kanade.tachiyomi.ui.journal

import dev.icerock.moko.resources.StringResource
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.i18n.MR

/** Tabs of the library that fill themselves. The ids are never those of a real category, which start at 0. */
enum class AutoShelf(val id: Long, val title: StringResource) {
    AlmostDone(-101, MR.strings.shelf_almost_done),
    LeftBehind(-102, MR.strings.shelf_left_behind),
    JustStarted(-103, MR.strings.shelf_just_started),
    ;

    companion object {
        private const val DAY = 24 * 60 * 60_000L
        private const val LEFT_AFTER = 30 * DAY

        fun of(id: Long): AutoShelf? = entries.find { it.id == id }

        /** The one shelf that says the most about [item], or null when it is on none. */
        fun of(item: LibraryManga, status: ReadingStatus?, now: Long): AutoShelf? = of(
            read = item.readCount,
            total = item.totalChapters,
            lastRead = item.lastRead?.toEpochMilliseconds() ?: 0,
            status = status,
            now = now,
        )

        internal fun of(read: Long, total: Long, lastRead: Long, status: ReadingStatus?, now: Long): AutoShelf? {
            val unread = total - read
            val isPutAway = status != null && status != ReadingStatus.Reading
            return when {
                isPutAway || unread <= 0 || (read == 0L && lastRead == 0L) -> null
                lastRead in 1 until now - LEFT_AFTER -> LeftBehind
                read >= 5 && (unread <= 5 || read >= total * 0.9) -> AlmostDone
                read < 5 && read < total * 0.5 -> JustStarted
                else -> null
            }
        }
    }
}
