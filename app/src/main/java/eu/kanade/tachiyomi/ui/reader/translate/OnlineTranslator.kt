package eu.kanade.tachiyomi.ui.reader.translate

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import tachiyomi.core.common.util.system.logcat
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Translates with Google Translate. It gets the text of the page, without cookies or anything about the user. */
@Inject
class OnlineTranslator(network: NetworkHelper) {

    private val client by lazy {
        network.client.newBuilder()
            .cookieJar(CookieJar.NO_COOKIES)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    /** Most answers take less than a second. One that hangs is asked for again instead of waited for. */
    private val quickClient by lazy { client.newBuilder().callTimeout(5, TimeUnit.SECONDS).build() }

    /**
     * All bubbles of a page go in one request, which is much faster than one by one.
     *
     * @param isHtml see [Glossary.mark].
     */
    suspend fun translate(
        texts: List<String>,
        from: String,
        to: String,
        isHtml: Boolean = false,
    ): List<String> = coroutineScope {
        val answers = split(texts).map { part -> async { send(part, from, to, isHtml) } }.awaitAll().flatten()
        // A busy server gives some of the texts back as they were. Those work the next time.
        val same = texts.indices.filter { isUntouched(texts[it], answers[it]) }
        if (same.isEmpty()) return@coroutineScope answers
        logcat { "${same.size} of ${texts.size} texts came back untranslated" }
        val again = same.zip(send(same.map { texts[it] }, from, to, isHtml)).toMap()
        answers.mapIndexed { index, answer -> again[index] ?: answer }
    }

    private suspend fun send(texts: List<String>, from: String, to: String, isHtml: Boolean): List<String> {
        val url = ADDRESS.newBuilder()
            .addQueryParameter("client", "gtx")
            .addQueryParameter("format", if (isHtml) "html" else "text")
            .addQueryParameter("sl", code(from))
            .addQueryParameter("tl", code(to))
            .build()
        val body = FormBody.Builder().apply { texts.forEach { add("q", it) } }.build()
        suspend fun ask(client: OkHttpClient) =
            client.newCall(POST(url.toString(), body = body)).awaitSuccess().use { it.body.string() }
        val answer = try {
            ask(quickClient)
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            ask(client)
        }
        val answers = parse(answer)
        if (answers.size != texts.size) throw IOException("Got ${answers.size} of ${texts.size} texts")
        return answers
    }

    internal companion object {
        private val ADDRESS = "https://translate.googleapis.com/translate_a/t".toHttpUrl()
        private const val MAX_LETTERS = 3000

        /** Names and short cries can be the same in both languages, a sentence is not. */
        fun isUntouched(text: String, answer: String) = (answer.isBlank() && text.any { it.isLetter() }) ||
            (text.count { it.isLetter() } > 3 && text.trim().equals(answer.trim(), ignoreCase = true))

        fun code(language: String): String = when (language.lowercase()) {
            "zh", "zh-hans", "zh-cn" -> "zh-CN"
            "zh-hk", "zh-tw", "zh-hant" -> "zh-TW"
            else -> language.substringBefore('-')
        }

        fun split(texts: List<String>): List<List<String>> {
            val parts = mutableListOf<MutableList<String>>()
            var letters = 0
            texts.forEach { text ->
                if (parts.isEmpty() || letters + text.length > MAX_LETTERS) {
                    parts += mutableListOf<String>()
                    letters = 0
                }
                parts.last() += text
                letters += text.length
            }
            return parts
        }

        /** An answer is a list of texts, or of texts with their language. */
        fun parse(answer: String): List<String> {
            val list = Json.parseToJsonElement(answer) as? JsonArray ?: throw IOException("Unknown answer")
            return list.map { item ->
                val text = if (item is JsonArray) item.firstOrNull() else item
                (text as? JsonPrimitive)?.content ?: throw IOException("Unknown answer")
            }
        }
    }
}
