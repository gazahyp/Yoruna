package eu.kanade.tachiyomi.ui.bookmark

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.data.backup.models.BackupPicture
import eu.kanade.tachiyomi.util.lang.Hash
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.system.logcat
import java.io.File
import java.io.InputStream

/** Keeps the bookmarked pages, with a small picture of each one. */
@Inject
@SingleIn(AppScope::class)
class PageBookmarkStore(
    context: Context,
    preferenceStore: PreferenceStore,
) {
    private val previewDir = File(context.filesDir, "page_bookmarks")

    val bookmarks: Preference<List<PageBookmark>> = preferenceStore.getObjectFromString(
        key = "page_bookmarks",
        defaultValue = emptyList(),
        serializer = { json.encodeToString(serializer, it) },
        deserializer = { json.decodeFromString(serializer, it) },
    )

    /** Returns whether the page is bookmarked now. */
    @Synchronized
    fun toggle(bookmark: PageBookmark): Boolean {
        val updated = bookmarks.get().toggled(bookmark)
        bookmarks.set(updated)
        return updated.isBookmarked(bookmark).also { if (!it) previewFile(bookmark).delete() }
    }

    @Synchronized
    fun remove(bookmark: PageBookmark) {
        bookmarks.set(bookmarks.get().without(bookmark))
        previewFile(bookmark).delete()
    }

    fun previewFile(bookmark: PageBookmark): File = File(previewDir, "${Hash.md5(bookmark.key)}.jpg")

    /** The small pictures for a backup. */
    fun stored(): List<BackupPicture.Stored> = bookmarks.get()
        .map { previewFile(it) }
        .map { BackupPicture.Stored(it, BackupPicture.BOOKMARK, it.name) }

    /** Puts a picture of a backup back, when its page is bookmarked. */
    fun restore(picture: BackupPicture) {
        val file = bookmarks.get().map { previewFile(it) }.find { it.name == picture.info } ?: return
        if (file.exists()) return
        previewDir.mkdirs()
        file.writeBytes(picture.bytes)
    }

    /** Saves a small copy of the page. Without one, the list shows the cover instead. */
    fun savePreview(bookmark: PageBookmark, stream: () -> InputStream) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            stream().use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0) return
            val options = BitmapFactory.Options().apply {
                inSampleSize = Integer.highestOneBit((bounds.outWidth / PREVIEW_WIDTH).coerceAtLeast(1))
            }
            val decoded = stream().use { BitmapFactory.decodeStream(it, null, options) } ?: return
            // A strip can be very tall; its top is enough to recognise it
            val height = decoded.height.coerceAtMost(decoded.width * 3 / 2)
            val preview = Bitmap.createBitmap(decoded, 0, 0, decoded.width, height)
            previewDir.mkdirs()
            previewFile(bookmark).outputStream().use { preview.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Could not save the bookmark preview" }
        }
    }

    private companion object {
        const val PREVIEW_WIDTH = 360
        val json = Json { ignoreUnknownKeys = true }
        val serializer = ListSerializer(PageBookmark.serializer())
    }
}
