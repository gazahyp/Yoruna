package eu.kanade.tachiyomi.ui.journal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.util.lang.Hash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.model.Manga
import java.io.File
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

/** Small pictures of the last pages of every comic, to remember the story after a long break. */
@Inject
@SingleIn(AppScope::class)
class StorySoFar(context: Context, private val preferences: UiPreferences) {

    private val folder = File(context.filesDir, "story_so_far")
    private val shown: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** @param pictures in the order of reading. */
    data class Story(val pictures: List<File>, val chapterName: String, val days: Int)

    /** The story when the last time was long ago, otherwise null. */
    suspend fun load(manga: Manga, now: Long = System.currentTimeMillis()): Story? = withContext(Dispatchers.IO) {
        if (!preferences.storySoFar.get()) return@withContext null
        val place = folderOf(manga)
        val name = File(place, NAME)
        val days = ((now - name.lastModified()) / DAY).toInt()
        if (!name.exists() || days < LONG_AGO) return@withContext null
        val pictures = place.listFiles { file -> file.extension == "jpg" }.orEmpty().sortedBy { it.name }
        if (pictures.isEmpty()) null else Story(pictures, name.readText(), days)
    }

    /** Whether the reader should show it by itself: only once after the app started. */
    fun takeTurn(manga: Manga): Boolean = shown.add(manga.key)

    /** Replaces the pictures of [manga] with [pages], which are in the order of reading. */
    @Synchronized
    fun save(manga: Manga, chapterName: String, pages: List<() -> InputStream>) {
        if (!preferences.storySoFar.get()) return
        try {
            val pictures = pages.takeLast(PAGES).mapNotNull(::shrink)
            if (pictures.isEmpty()) return
            val place = folderOf(manga)
            place.deleteRecursively()
            place.mkdirs()
            pictures.forEachIndexed { index, picture ->
                File(place, "$index.jpg").outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            }
            File(place, NAME).writeText(chapterName)
            folder.listFiles().orEmpty()
                .sortedByDescending { File(it, NAME).lastModified() }
                .drop(COMICS)
                .forEach { it.deleteRecursively() }
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Could not keep the last pages" }
        }
    }

    @Synchronized
    fun remove(manga: Manga) {
        folderOf(manga).deleteRecursively()
    }

    @Synchronized
    fun clear() {
        folder.deleteRecursively()
    }

    private fun shrink(stream: () -> InputStream): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        stream().use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) {
            null
        } else {
            val options = BitmapFactory.Options().apply {
                inSampleSize = Integer.highestOneBit((bounds.outWidth / WIDTH).coerceAtLeast(1))
            }
            stream().use { BitmapFactory.decodeStream(it, null, options) }?.let { page ->
                // A strip can be very tall; its middle is enough to remember what happened
                val height = page.height.coerceAtMost(page.width * 3 / 2)
                Bitmap.createBitmap(page, 0, (page.height - height) / 2, page.width, height)
            }
        }
    } catch (e: Exception) {
        // The chapter was closed or deleted in the meantime
        logcat(LogPriority.DEBUG, e) { "Could not read a page" }
        null
    }

    private fun folderOf(manga: Manga) = File(folder, Hash.md5(manga.key))

    private val Manga.key: String get() = "$source|$url"

    companion object {
        const val PAGES = 4
        const val LONG_AGO = 7
        private const val COMICS = 100
        private const val WIDTH = 480
        private const val DAY = 24 * 60 * 60_000L
        private const val NAME = "chapter.txt"
    }
}
