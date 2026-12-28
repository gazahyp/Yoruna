package eu.kanade.tachiyomi.data.updater

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.await
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.time.Duration

/**
 * Downloads [link] to [file], and goes on from the part that [file] already holds. What arrived stays in [file] when
 * this fails.
 *
 * @param onProgress gets the bytes that are there and the size of the whole file, or -1 when that is not known.
 */
internal suspend fun OkHttpClient.downloadTo(
    link: String,
    file: File,
    onProgress: (downloaded: Long, total: Long) -> Unit,
) = coroutineScope {
    val existing = file.length()
    val request = GET(link).newBuilder()
        // The size of a packed answer says nothing about the size of the file
        .header("Accept-Encoding", "identity")
        .apply { if (existing > 0) header("Range", "bytes=$existing-") }
        .build()
    // The usual limit of two minutes for a whole call is too short for a big file on a slow connection
    val client = newBuilder().cache(null).callTimeout(Duration.ZERO).build()

    val call = client.newCall(request)
    // Reading waits for data and does not notice a cancelled coroutine, so end the call itself
    val watcher = launch {
        try {
            awaitCancellation()
        } finally {
            call.cancel()
        }
    }

    call.await().use { response ->
        if (response.code == HTTP_RANGE_NOT_SATISFIABLE) {
            file.delete()
            throw IOException("The part that is there does not fit the file")
        }
        if (!response.isSuccessful) throw HttpException(response.code)

        val isResumed = response.code == HTTP_PARTIAL
        var downloaded = if (isResumed) existing else 0L
        val length = response.body.contentLength()
        val total = if (length >= 0) length + downloaded else -1L
        onProgress(downloaded, total)

        file.parentFile?.mkdirs()
        FileOutputStream(file, isResumed).use { output ->
            val input = response.body.byteStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                output.write(buffer, 0, count)
                downloaded += count
                onProgress(downloaded, total)
            }
        }
        if (total >= 0 && downloaded != total) throw IOException("Got $downloaded of $total bytes")
    }
    watcher.cancel()
}

private const val HTTP_PARTIAL = 206
private const val HTTP_RANGE_NOT_SATISFIABLE = 416
