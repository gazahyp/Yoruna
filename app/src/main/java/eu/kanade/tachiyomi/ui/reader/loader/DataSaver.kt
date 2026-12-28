package eu.kanade.tachiyomi.ui.reader.loader

import android.content.Context
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.newCachelessCallWithProgress
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences.DataSaverMode
import eu.kanade.tachiyomi.util.system.activeNetworkState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import logcat.LogPriority
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import tachiyomi.core.common.util.system.logcat

/**
 * Gets smaller copies of pages from the public image service wsrv.nl, which fetches and shrinks the original.
 * MangaDex blocks that service, but has small copies of its own.
 */
@Inject
class DataSaver(
    private val context: Context,
    private val network: NetworkHelper,
    private val preferences: ReaderPreferences,
) {
    private val mangaDexLock = Mutex()
    private var mangaDexChapter: Pair<String, MangaDexAnswer.Chapter>? = null

    /** Null when the original has to be used: saving is off, or the service can't handle this page. */
    suspend fun getImage(source: HttpSource, page: Page): Response? {
        if (!isOn()) return null
        return try {
            val answer = mangaDexAnswer(page.url)
            val response = when {
                answer != null -> getMangaDexImage(source, page, answer)
                source.changesImages() -> null
                else -> smallImageUrl(page.imageUrl.orEmpty())
                    ?.let { network.client.newCachelessCallWithProgress(GET(it), page).awaitSuccess() }
            } ?: return null
            if (response.body.contentType()?.type == "image") {
                response
            } else {
                response.close()
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.INFO, e) { "No small copy of this page, using the original" }
            null
        }
    }

    private suspend fun getMangaDexImage(source: HttpSource, page: Page, answer: String): Response? {
        val original = page.imageUrl ?: return null
        val chapter = mangaDexLock.withLock {
            mangaDexChapter?.takeIf { it.first == answer }?.second
                ?: network.client.newCall(GET(answer)).awaitSuccess()
                    .use { json.decodeFromString<MangaDexAnswer>(it.body.string()).chapter }
                    .also { mangaDexChapter = answer to it }
        }
        val small = chapter.smallCopyOf(original) ?: return null
        // The source knows which server to ask, so it only gets another name for the file
        return try {
            page.imageUrl = small
            source.getImage(page)
        } finally {
            page.imageUrl = original
        }
    }

    private fun isOn(): Boolean = when (preferences.dataSaver.get()) {
        DataSaverMode.OFF -> false
        DataSaverMode.MOBILE_DATA -> !context.activeNetworkState().isWifi
        DataSaverMode.ALWAYS -> true
    }

    /** Some sources mix up the parts of a page and put them right in their own client, so no one else can read them. */
    private fun HttpSource.changesImages(): Boolean {
        val known = network.client.interceptors + network.client.networkInterceptors
        return (client.interceptors + client.networkInterceptors).any { it !in known && !isFromApp(it) }
    }

    @Serializable
    internal data class MangaDexAnswer(val chapter: Chapter) {
        @Serializable
        data class Chapter(val hash: String, val data: List<String>, val dataSaver: List<String>) {
            fun smallCopyOf(original: String): String? {
                val small = dataSaver.getOrNull(data.indexOf(original.substringAfterLast('/'))) ?: return null
                val folder = "/data/$hash/"
                if (folder !in original || data.size != dataSaver.size) return null
                return original.substringBefore(folder) + "/data-saver/$hash/$small"
            }
        }
    }

    internal companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val MANGADEX_ANSWER = """https://api\.mangadex\.org/at-home/server/[\w-]+""".toRegex()

        /** The address that lists the files of a MangaDex chapter; the source keeps it with every page. */
        fun mangaDexAnswer(pageUrl: String): String? = MANGADEX_ANSWER.find(pageUrl)?.value

        private val SERVICE = "https://wsrv.nl/".toHttpUrl()
        private const val WIDTH = "1080"
        private const val QUALITY = "70"

        /** Limits on the number of requests come from the app and don't touch the images. */
        fun isFromApp(interceptor: Interceptor): Boolean {
            return interceptor.javaClass.name.startsWith("eu.kanade.tachiyomi.network.")
        }

        fun smallImageUrl(original: String): HttpUrl? {
            val url = original.toHttpUrlOrNull() ?: return null
            // A fragment is a note from the source to itself, usually on how to repair the image
            if (url.fragment != null || url.encodedPath.endsWith(".gif", ignoreCase = true)) return null
            return SERVICE.newBuilder()
                .addQueryParameter("url", original)
                .addQueryParameter("w", WIDTH)
                .addQueryParameter("q", QUALITY)
                .addQueryParameter("output", "webp")
                // Never larger than the original
                .addQueryParameter("we", null)
                .build()
        }
    }
}
