package eu.kanade.tachiyomi.data.coil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.website.Website
import eu.kanade.tachiyomi.source.website.WebsiteParser
import eu.kanade.tachiyomi.util.asJsoup
import eu.kanade.tachiyomi.util.lang.Hash
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/** The icon a site the user added shows in browsers, kept on the device once found. */
class WebsiteIconFetcher(
    private val context: Context,
    private val website: Website,
    private val network: NetworkHelper,
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val file = File(context.cacheDir, "website_icons/${Hash.sha256(website.url)}")
        if (file.exists()) decode(file.readBytes())?.let { return result(it, DataSource.DISK) }

        // The list shows the icon again and again, while the site won't have one a moment later
        check(failures[website.url]?.hasNotPassedNow() != true) { "${website.url} had no icon a moment ago" }
        candidates().forEach { url ->
            val bytes = attempt { download(url) } ?: return@forEach
            val bitmap = decode(bytes) ?: return@forEach
            attempt {
                file.parentFile?.mkdirs()
                file.writeBytes(bytes)
            }
            return result(bitmap, DataSource.NETWORK)
        }
        failures[website.url] = TimeSource.Monotonic.markNow() + RETRY_AFTER
        error("${website.url} has no icon")
    }

    private suspend fun candidates(): List<String> {
        val page = attempt { network.client.newCall(GET(website.url)).awaitSuccess().asJsoup() }
        val common = website.url.toHttpUrl().let { url ->
            listOf("/apple-touch-icon.png", "/favicon.ico").mapNotNull { url.resolve(it)?.toString() }
        }
        return (page?.let(WebsiteParser::icons).orEmpty() + common).distinct()
    }

    private suspend fun download(url: String): ByteArray? {
        return network.client.newCall(GET(url)).awaitSuccess().use { response ->
            val source = response.body.source()
            // Not an icon when it's larger
            if (source.request(MAX_BYTES + 1)) null else source.readByteArray()
        }
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        val size = maxOf(options.outWidth, options.outHeight)
        if (size <= 1) return null
        options.inJustDecodeBounds = false
        options.inSampleSize = (size / MAX_SIZE).coerceAtLeast(1)
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun result(bitmap: Bitmap, source: DataSource) = ImageFetchResult(
        image = bitmap.asImage(),
        isSampled = false,
        dataSource = source,
    )

    private inline fun <T> attempt(block: () -> T): T? {
        return try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val MAX_BYTES = 1024L * 1024
        const val MAX_SIZE = 192
        val RETRY_AFTER = 5.minutes
        val failures = ConcurrentHashMap<String, TimeSource.Monotonic.ValueTimeMark>()
    }
}
