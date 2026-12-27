package eu.kanade.tachiyomi.ui.bookmark

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/** One bookmarked page. Urls instead of ids, so it survives a backup and restore. */
@Immutable
@Serializable
data class PageBookmark(
    val source: Long,
    val mangaUrl: String,
    val chapterUrl: String,
    /** Starts at 0. */
    val page: Int,
    val title: String = "",
    val chapterName: String = "",
    val addedAt: Long = 0,
) {
    val key: String
        get() = "$source|$mangaUrl|$chapterUrl|$page"
}

fun List<PageBookmark>.isBookmarked(bookmark: PageBookmark): Boolean = any { it.key == bookmark.key }

/** Newest first, with [bookmark] added, or removed when the page was already bookmarked. */
fun List<PageBookmark>.toggled(bookmark: PageBookmark): List<PageBookmark> {
    return if (isBookmarked(bookmark)) without(bookmark) else listOf(bookmark) + this
}

fun List<PageBookmark>.without(bookmark: PageBookmark): List<PageBookmark> = filterNot { it.key == bookmark.key }
