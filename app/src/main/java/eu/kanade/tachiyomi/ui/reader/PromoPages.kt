package eu.kanade.tachiyomi.ui.reader

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import okio.Buffer
import okio.HashingSource
import okio.source
import tachiyomi.core.common.util.system.logcat
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.time.Duration.Companion.seconds

/** Finds the pages that aren't part of a comic, by the pictures that come back in its chapters. */
@Inject
@SingleIn(AppScope::class)
class PromoPages(
    context: Context,
    private val json: Json,
    @AppCoroutineScope private val appScope: CoroutineScope,
) {

    private val file = File(context.filesDir, "promo_pages.json")
    private val mutex = Mutex()
    private var memory: PromoMemory? = null
    private var saving: Job? = null

    /**
     * Looks at [page], which is loaded. Returns all pictures to leave out if this one is among them or if it told which
     * others are.
     *
     * @param pageCount how many pages its chapter has.
     * @param isRemembered whether later chapters can be compared with this one.
     */
    suspend fun check(
        comic: Long,
        source: Long,
        page: ReaderPage,
        pageCount: Int,
        isRemembered: Boolean,
    ): Set<String> {
        if (page.index !in PromoMemory.places(pageCount)) return emptySet()
        val picture = pictureOf(page) ?: return emptySet()
        return mutex.withLock {
            val before = load()
            val chapter = page.chapter.chapter
            val key = if (chapter.isRecognizedNumber) chapter.chapterNumber.toString() else chapter.url
            val after = if (isRemembered) before.add(comic, key, source, pageCount, page.index, picture) else before
            if (after !== before) save(after)
            if (picture in after.promos || after.promos != before.promos) after.promos else emptySet()
        }
    }

    /** Leaves out pages like [page] from now on. Returns all pictures to leave out, or null if it can't be read. */
    suspend fun hide(page: ReaderPage): Set<String>? {
        val picture = pictureOf(page) ?: return null
        return mutex.withLock { load().hide(picture).also(::save).promos }
    }

    /** Shows [pictures] from now on, whatever they are. Returns the ones that are still left out. */
    suspend fun keep(pictures: Set<String>): Set<String> =
        mutex.withLock { load().keep(pictures).also(::save).promos }

    private suspend fun pictureOf(page: ReaderPage): String? {
        page.picture?.let { return it }
        val stream = page.stream ?: return null
        return try {
            withContext(Dispatchers.IO) { hash(stream()) }.also { page.picture = it }
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            logcat(LogPriority.WARN, e) { "Cannot compare page ${page.number}" }
            null
        }
    }

    private suspend fun hash(stream: InputStream): String {
        val source = HashingSource.sha256(stream.source())
        source.use {
            val buffer = Buffer()
            while (it.read(buffer, CHUNK) != -1L) {
                currentCoroutineContext().ensureActive()
                buffer.clear()
            }
        }
        return source.hash.hex().take(HASH_LENGTH)
    }

    private suspend fun load(): PromoMemory = memory ?: withContext(Dispatchers.IO) {
        try {
            if (file.exists()) json.decodeFromString<PromoMemory>(file.readText()) else PromoMemory()
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e)
            PromoMemory()
        }
    }.also { memory = it }

    /** Writes [new] once no more changes come in, as the pages of a chapter load all at once. */
    private fun save(new: PromoMemory) {
        memory = new
        saving?.cancel()
        saving = appScope.launch(Dispatchers.IO) {
            delay(SAVE_DELAY)
            val temporary = File(file.path + ".tmp")
            try {
                temporary.writeText(json.encodeToString(new))
                if (!temporary.renameTo(file)) throw IOException("Cannot replace ${file.name}")
            } catch (e: IOException) {
                logcat(LogPriority.WARN, e)
            }
        }
    }

    private companion object {
        const val CHUNK = 64L * 1024
        const val HASH_LENGTH = 20
        val SAVE_DELAY = 3.seconds
    }
}
