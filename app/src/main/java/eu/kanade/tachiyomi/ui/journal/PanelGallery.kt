package eu.kanade.tachiyomi.ui.journal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.ui.bookmark.PageBookmark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import java.io.File
import java.io.IOException
import java.io.InputStream

/** @param place where the picture is from, to open that page again. */
@Serializable
data class GalleryItem(val id: String, val place: PageBookmark)

/** The panels and pages that the user likes, as pictures that stay when the chapter is deleted. */
@Inject
@SingleIn(AppScope::class)
class PanelGallery(context: Context, preferenceStore: PreferenceStore) {

    private val folder = File(context.filesDir, "panel_gallery")

    private val all: Preference<List<GalleryItem>> = preferenceStore.getObjectFromString(
        key = "panel_gallery",
        defaultValue = emptyList(),
        serializer = { json.encodeToString(serializer, it) },
        deserializer = { json.decodeFromString(serializer, it) },
    )

    /** The newest first. Without those that a backup of another phone knows, but not their pictures. */
    fun items(): Flow<List<GalleryItem>> = all.changes()
        .map { items -> items.filter { fileOf(it).exists() } }
        .flowOn(Dispatchers.IO)

    fun fileOf(item: GalleryItem): File = File(folder, item.id)

    suspend fun add(panel: Bitmap, place: PageBookmark) = withContext(Dispatchers.IO) {
        add(place) { file -> file.outputStream().use { panel.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) } }
    }

    /** Keeps the page as it is, unless it is a strip that is too tall to show as one picture. */
    suspend fun add(stream: () -> InputStream, place: PageBookmark) = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        stream().use { BitmapFactory.decodeStream(it, null, bounds) }
        val sample = sampleFor(bounds.outWidth, bounds.outHeight)
        if (sample == 1) {
            add(place) { file -> stream().use { from -> file.outputStream().use { from.copyTo(it) } } }
        } else {
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val page = stream().use { BitmapFactory.decodeStream(it, null, options) }
                ?: throw IOException("Could not read the page")
            add(page, place)
        }
    }

    private fun add(place: PageBookmark, write: (File) -> Unit) {
        folder.mkdirs()
        val item = GalleryItem(id = "${System.currentTimeMillis()}_${place.key.hashCode().toUInt()}", place = place)
        val file = fileOf(item)
        try {
            write(file)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        synchronized(this) { all.set(listOf(item) + all.get()) }
    }

    @Synchronized
    fun remove(item: GalleryItem) {
        all.set(all.get().filterNot { it.id == item.id })
        fileOf(item).delete()
    }

    internal companion object {
        private const val QUALITY = 92
        private const val MOST_PIXELS = 12_000_000L
        private val json = Json { ignoreUnknownKeys = true }
        private val serializer = ListSerializer(GalleryItem.serializer())

        /** How many times smaller a page must be. Unknown sizes stay as they are. */
        fun sampleFor(width: Int, height: Int): Int {
            var sample = 1
            while (width.toLong() * height / (sample.toLong() * sample) > MOST_PIXELS) sample *= 2
            return sample
        }
    }
}
