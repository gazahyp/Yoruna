package eu.kanade.tachiyomi.data.updater

import eu.kanade.tachiyomi.network.HttpException
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class ResumableDownloadTest {

    @TempDir
    lateinit var folder: File

    private val file get() = File(folder, "update.part")
    private val content = ByteArray(300_000) { (it % 251).toByte() }
    private val requests = mutableListOf<Request>()

    @Test
    fun `downloads the whole file and tells how far it is`() = runTest {
        val progress = mutableListOf<Pair<Long, Long>>()

        client { answer(200, content.toResponseBody()) }.downloadTo(LINK, file) { done, total ->
            progress += done to total
        }

        assertArrayEquals(content, file.readBytes())
        assertNull(requests.single().header("Range"))
        assertEquals(0L to 300_000L, progress.first())
        assertEquals(300_000L to 300_000L, progress.last())
    }

    @Test
    fun `goes on after a lost connection`() = runTest {
        val client = client { request ->
            val start = request.header("Range")?.removePrefix("bytes=")?.removeSuffix("-")?.toInt()
            if (start == null) {
                answer(200, droppedAfter(100_000))
            } else {
                answer(206, content.copyOfRange(start, content.size).toResponseBody())
            }
        }

        assertThrows<IOException> { client.downloadTo(LINK, file) { _, _ -> } }
        val kept = file.length()
        val progress = mutableListOf<Pair<Long, Long>>()
        client.downloadTo(LINK, file) { done, total -> progress += done to total }

        assertEquals("bytes=$kept-", requests.last().header("Range"))
        assertEquals(kept to 300_000L, progress.first())
        assertArrayEquals(content, file.readBytes())
    }

    @Test
    fun `starts over when the server sends the whole file again`() = runTest {
        file.writeBytes(ByteArray(5_000) { 9 })

        client { answer(200, content.toResponseBody()) }.downloadTo(LINK, file) { _, _ -> }

        assertArrayEquals(content, file.readBytes())
    }

    @Test
    fun `drops a part that does not fit`() = runTest {
        file.writeBytes(ByteArray(400_000))

        assertThrows<IOException> {
            client { answer(416, "".toResponseBody()) }.downloadTo(LINK, file) { _, _ -> }
        }

        assertFalse(file.exists())
    }

    @Test
    fun `keeps the part when the server has a problem`() = runTest {
        file.writeBytes(ByteArray(10))

        assertThrows<HttpException> {
            client { answer(503, "".toResponseBody()) }.downloadTo(LINK, file) { _, _ -> }
        }

        assertEquals(10, file.length())
    }

    @Test
    fun `has no time limit for the whole download`() = runTest {
        var limit = -1L
        val client = OkHttpClient.Builder()
            .callTimeout(2, TimeUnit.MINUTES)
            .addInterceptor {
                limit = it.call().timeout().timeoutNanos()
                it.request().answer(200, content.toResponseBody())
            }
            .build()

        client.downloadTo(LINK, file) { _, _ -> }

        assertEquals(0, limit)
    }

    private fun client(respond: Request.(Request) -> Response) = OkHttpClient.Builder()
        .addInterceptor(
            Interceptor {
                requests += it.request()
                it.request().run { respond(this) }
            },
        )
        .build()

    private fun Request.answer(code: Int, body: ResponseBody) = Response.Builder()
        .request(this)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("")
        .body(body)
        .build()

    /** Says that the whole file comes, but loses the connection after [count] bytes. */
    private fun droppedAfter(count: Int): ResponseBody {
        val source = object : ForwardingSource(Buffer().write(content, 0, count)) {
            override fun read(sink: Buffer, byteCount: Long): Long {
                val read = super.read(sink, byteCount)
                if (read < 0) throw IOException("Connection reset")
                return read
            }
        }
        return source.buffer().asResponseBody(null, content.size.toLong())
    }

    private companion object {
        const val LINK = "https://example.org/update.apk"
    }
}
