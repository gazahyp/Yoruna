package eu.kanade.tachiyomi.ui.reader.translate

import android.content.Context
import com.jakewharton.disklrucache.DiskLruCache
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.serialization.json.Json
import logcat.LogPriority
import okio.ByteString.Companion.encodeUtf8
import okio.buffer
import okio.sink
import okio.source
import tachiyomi.core.common.util.system.logcat
import java.io.File
import java.io.IOException

/** Keeps translated pages when the app closes, so that a chapter that was translated once opens without waiting. */
@Inject
@SingleIn(AppScope::class)
class TranslationCache(private val context: Context) {

    private val cache by lazy { DiskLruCache.open(File(context.cacheDir, "translated_pages"), 1, 1, MAX_BYTES) }

    fun has(key: String): Boolean = attempt { cache.get(name(key))?.use { true } } ?: false

    fun get(key: String): TranslatedPage? = attempt {
        cache.get(name(key))?.use { entry ->
            val source = entry.getInputStream(0).source().buffer()
            val texts = Json.decodeFromString<PageTexts>(source.readUtf8LineStrict())
            TranslatedPage(source.readByteString(), texts)
        }
    }

    fun put(key: String, page: TranslatedPage) {
        attempt {
            val editor = cache.edit(name(key)) ?: return@attempt
            try {
                editor.newOutputStream(0).sink().buffer().use {
                    it.writeUtf8(Json.encodeToString(page.texts)).writeByte('\n'.code).write(page.image)
                }
                editor.commit()
            } finally {
                editor.abortUnlessCommitted()
            }
        }
    }

    private fun name(key: String) = key.encodeUtf8().md5().hex()

    /** Without the cache everything still works, only slower. */
    private fun <T> attempt(action: () -> T): T? = try {
        action()
    } catch (e: IOException) {
        logcat(LogPriority.WARN, e)
        null
    } catch (e: IllegalArgumentException) {
        logcat(LogPriority.WARN, e)
        null
    }

    private companion object {
        const val MAX_BYTES = 200L * 1024 * 1024
    }
}
