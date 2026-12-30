package tachiyomi.presentation.widget

import kotlinx.coroutines.flow.Flow
import tachiyomi.domain.manga.model.MangaCover

/** Where the "continue reading" widget gets its comic from. */
interface ContinueReading {
    /** The comic that was read last. Null if there is none that the home screen may show. */
    fun subscribe(): Flow<Item?>

    /**
     * @param chapterId the chapter that was read last, even if it is finished.
     * @param progress how far that is, in words.
     */
    data class Item(
        val mangaId: Long,
        val chapterId: Long,
        val title: String,
        val progress: String,
        val cover: MangaCover,
    )
}
