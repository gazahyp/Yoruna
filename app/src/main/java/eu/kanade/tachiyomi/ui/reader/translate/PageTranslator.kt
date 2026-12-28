package eu.kanade.tachiyomi.ui.reader.translate

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.get
import androidx.core.graphics.withTranslation
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.Buffer
import okio.BufferedSource
import okio.ByteString
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.decoder.ImageDecoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Writes the translation over the text of a page. Reading the text and translating it both happen on the phone; only
 * the language itself is downloaded once.
 */
@Inject
@SingleIn(AppScope::class)
class PageTranslator(private val preferences: ReaderPreferences) {

    // One page at a time: a long strip takes a lot of memory
    private val mutex = Mutex()
    private val done = object : LruCache<String, ByteString>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ByteString) = value.size.coerceAtLeast(1)
    }
    private val recognizers = mutableMapOf<Script, TextRecognizer>()
    private var translator: Pair<String, Translator>? = null

    /** Whether [translate] has the answer for this page already. */
    fun isKnown(page: ByteString): Boolean = done[key(page)] != null

    private fun key(page: ByteString) = "${targetLanguage()} ${page.md5().hex()}"

    /**
     * Returns the page with its text translated, or null when there is nothing to translate.
     *
     * @param sourceLanguage language of the source, such as "ja". Others, such as "all", are detected.
     */
    suspend fun translate(page: ByteString, sourceLanguage: String?): BufferedSource? {
        if (ImageUtil.isAnimatedAndSupported(Buffer().write(page))) return null
        val target = targetLanguage()
        val key = key(page)
        val result = done[key] ?: mutex.withLock {
            done[key] ?: withContext(Dispatchers.Default) {
                (render(page, sourceLanguage?.lowercase(), target) ?: ByteString.EMPTY).also { done.put(key, it) }
            }
        }
        // An empty result stands for a page without anything to translate
        return if (result.size == 0) null else Buffer().write(result)
    }

    fun targetLanguage(): String {
        preferences.translateTo.get().takeIf { it.isNotEmpty() }?.let { return it }
        val locale = AppCompatDelegate.getApplicationLocales()[0] ?: Locale.getDefault()
        return TranslateLanguage.fromLanguageTag(locale.toLanguageTag().substringBefore('-'))
            ?: TranslateLanguage.ENGLISH
    }

    private suspend fun render(original: ByteString, sourceLanguage: String?, target: String): ByteString? {
        val bitmap = decode(original) ?: return null
        try {
            val (script, found) = read(bitmap, sourceLanguage)
            val regions = TextRegion.merge(found, isRightToLeft = script == Script.JAPANESE)
                .map { it.copy(text = TextRegion.clean(it.text, hasSpaces = script.hasSpaces)) }
                .filter { region -> region.text.count { it.isLetter() } > 1 }
            if (regions.isEmpty()) return null
            val from = script.language ?: detect(regions.joinToString("\n") { it.text }, sourceLanguage) ?: return null
            if (from == target) return null

            val translator = translator(from, target)
            val canvas = Canvas(bitmap)
            regions.forEach { region ->
                val text = translator.translate(TextRegion.lowerCapitals(region.text)).await().trim()
                if (text.isNotEmpty() &&
                    !text.equals(region.text, ignoreCase = true)
                ) {
                    canvas.write(bitmap, region, region.margin(regions), text)
                }
            }
            val output = Buffer()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output.outputStream())
            return output.readByteString()
        } finally {
            bitmap.recycle()
        }
    }

    private fun decode(page: ByteString): Bitmap? {
        val bytes = page.toByteArray()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val pixels = bounds.outWidth.toLong() * bounds.outHeight
        val options = BitmapFactory.Options().apply {
            inMutable = true
            // A very long strip gets fewer colours, and after that fewer details, to fit in the memory
            if (pixels > MAX_PIXELS) inPreferredConfig = Bitmap.Config.RGB_565
            inSampleSize = if (pixels > MAX_PIXELS * 2) 2 else 1
        }
        if (pixels > MAX_PIXELS * 8) return null
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.let { return it }
        // Formats that Android does not know, such as JPEG XL
        val decoder = ImageDecoder.newInstance(bytes.inputStream()) ?: return null
        val decoded = try {
            decoder.decode()
        } finally {
            decoder.recycle()
        } ?: return null
        if (decoded.isMutable) return decoded
        return decoded.copy(Bitmap.Config.ARGB_8888, true).also { decoded.recycle() }
    }

    private suspend fun read(bitmap: Bitmap, sourceLanguage: String?): Pair<Script, List<TextRegion>> {
        val known = when (sourceLanguage?.substringBefore('-')) {
            "ja" -> Script.JAPANESE
            "ko" -> Script.KOREAN
            "zh" -> Script.CHINESE
            null, "", "all", "other" -> null
            else -> Script.LATIN
        }
        val found = (if (known != null) listOf(known) else Script.entries).associateWith { mutableListOf<TextRegion>() }
        fun best() = found.maxBy { (script, regions) ->
            regions.sumOf { region -> region.text.count { script.isOwn(it) } }
        }.toPair()

        // Long strips are read in overlapping parts, because small letters get lost when they are read at once
        val step = (bitmap.width * 2).coerceIn(MIN_PART, MAX_PART)
        var scripts = found.keys
        for (top in 0 until bitmap.height step step) {
            currentCoroutineContext().ensureActive()
            // The picture has to stay until the reading ends, even when nobody waits for it any more
            val texts = withContext(NonCancellable) { read(bitmap, top, step, scripts) }
            texts.forEach { (script, regions) -> found.getValue(script) += regions }
            if (scripts.size > 1) {
                // Once there is enough text to know the script, the rest of the strip needs only that one
                val (script, regions) = best()
                if (regions.sumOf { region -> region.text.count { script.isOwn(it) } } >= CLEAR) scripts = setOf(script)
            }
        }
        return best()
    }

    private suspend fun read(bitmap: Bitmap, top: Int, step: Int, scripts: Set<Script>): Map<Script, List<TextRegion>> {
        val overlap = step / 4
        val from = (top - overlap).coerceAtLeast(0)
        val to = (top + step + overlap).coerceAtMost(bitmap.height)
        if (to - from < MIN_SIZE || bitmap.width < MIN_SIZE) return emptyMap()
        val isWhole = from == 0 && to == bitmap.height
        val part = if (isWhole) bitmap else bitmap.part(from, to)
        try {
            return scripts.associateWith { script ->
                val recognizer = recognizers.getOrPut(script) { script.open() }
                recognizer.process(InputImage.fromBitmap(part, 0)).await().textBlocks.mapNotNull { block ->
                    val box = block.boundingBox ?: return@mapNotNull null
                    // Drawn sounds and scribbles are read as nonsense
                    if (block.lines.map { it.confidence }.average() < MIN_CONFIDENCE) return@mapNotNull null
                    val sizes = block.lines.mapNotNull { line ->
                        line.boundingBox?.let { minOf(it.width(), it.height()) }
                    }
                    TextRegion(
                        left = box.left.coerceIn(0, bitmap.width),
                        top = (box.top + from).coerceIn(0, bitmap.height),
                        right = box.right.coerceIn(0, bitmap.width),
                        bottom = (box.bottom + from).coerceIn(0, bitmap.height),
                        text = block.text,
                        lineHeight = if (sizes.isEmpty()) box.height() else sizes.average().toInt(),
                    )
                }.filter { it.centerY in top until top + step && it.width > 0 && it.height > 0 }
            }
        } finally {
            if (part !== bitmap) part.recycle()
        }
    }

    /** The text is read from full colours only. */
    private fun Bitmap.part(from: Int, to: Int): Bitmap {
        val part = Bitmap.createBitmap(this, 0, from, width, to - from)
        if (part.config == Bitmap.Config.ARGB_8888) return part
        return part.copy(Bitmap.Config.ARGB_8888, false).also { part.recycle() }
    }

    private suspend fun detect(text: String, sourceLanguage: String?): String? {
        val identifier = LanguageIdentification.getClient()
        val detected = try {
            identifier.identifyLanguage(text).await()
        } finally {
            identifier.close()
        }
        return TranslateLanguage.fromLanguageTag(detected)
            ?: sourceLanguage?.substringBefore('-')?.let(TranslateLanguage::fromLanguageTag)
    }

    private suspend fun translator(from: String, to: String): Translator {
        val key = "$from-$to"
        translator?.let { (name, open) -> if (name == key) return open else open.close() }
        translator = null
        val options = TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build()
        val opened = Translation.getClient(options)
        try {
            withTimeout(DOWNLOAD_TIME) { opened.downloadModelIfNeeded(DownloadConditions.Builder().build()).await() }
        } catch (e: Throwable) {
            opened.close()
            throw e
        }
        translator = key to opened
        return opened
    }

    /** Covers the old text with the colour around it and fits [text] in the same place. */
    private fun Canvas.write(bitmap: Bitmap, region: TextRegion, margin: Float, text: String) {
        val box = RectF(
            (region.left - margin).coerceAtLeast(0f),
            (region.top - margin).coerceAtLeast(0f),
            (region.right + margin).coerceAtMost(bitmap.width.toFloat()),
            (region.bottom + margin).coerceAtMost(bitmap.height.toFloat()),
        )
        val background = bitmap.colorAround(box)
        drawRoundRect(box, margin * 2, margin * 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = background })

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (ColorUtils.calculateLuminance(background) > 0.4) Color.BLACK else Color.WHITE
            typeface = Typeface.DEFAULT_BOLD
        }
        val width = (box.width() - margin).toInt().coerceAtLeast(1)
        val layout = fit(text, paint, width, box.height(), largest = region.lineHeight * 1.1f)
        withTranslation(box.left + margin / 2, box.top + (box.height() - layout.height) / 2) { layout.draw(this) }
    }

    /** The largest text that fits without a word being cut. */
    private fun fit(text: String, paint: TextPaint, width: Int, height: Float, largest: Float): StaticLayout {
        val words = text.split(' ')
        var size = largest.coerceIn(MIN_TEXT, MAX_TEXT)
        while (true) {
            paint.textSize = size
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .setLineSpacing(0f, 0.95f)
                .build()
            val fits = layout.height <= height && words.all { paint.measureText(it) <= width }
            if (fits || size <= MIN_TEXT) return layout
            size = (size * 0.92f).coerceAtLeast(MIN_TEXT)
        }
    }

    /** The most common colour on the edge of [box]. */
    private fun Bitmap.colorAround(box: RectF): Int {
        val left = box.left.toInt()
        val top = box.top.toInt()
        val right = (box.right.toInt() - 1).coerceAtLeast(left)
        val bottom = (box.bottom.toInt() - 1).coerceAtLeast(top)
        val edge = buildList {
            for (x in left..right step ((right - left) / 24).coerceAtLeast(1)) {
                add(this@colorAround[x, top])
                add(this@colorAround[x, bottom])
            }
            for (y in top..bottom step ((bottom - top) / 24).coerceAtLeast(1)) {
                add(this@colorAround[left, y])
                add(this@colorAround[right, y])
            }
        }
        val common = edge.groupBy { color ->
            Triple(
                Color.red(color) / 32,
                Color.green(color) / 32,
                Color.blue(color) / 32,
            )
        }
            .values.maxBy { it.size }
        return common[common.size / 2] or 0xFF000000.toInt()
    }

    private enum class Script(val language: String?, val hasSpaces: Boolean) {
        LATIN(null, true),
        JAPANESE(TranslateLanguage.JAPANESE, false),
        KOREAN(TranslateLanguage.KOREAN, true),
        CHINESE(TranslateLanguage.CHINESE, false),
        ;

        fun open(): TextRecognizer = TextRecognition.getClient(
            when (this) {
                LATIN -> TextRecognizerOptions.DEFAULT_OPTIONS
                JAPANESE -> JapaneseTextRecognizerOptions.Builder().build()
                KOREAN -> KoreanTextRecognizerOptions.Builder().build()
                CHINESE -> ChineseTextRecognizerOptions.Builder().build()
            },
        )

        /** Whether [char] speaks for this script. Chinese characters are in Japanese text too, so kana count more. */
        fun isOwn(char: Char): Boolean {
            val script = Character.UnicodeScript.of(char.code)
            return when (this) {
                LATIN -> script == Character.UnicodeScript.LATIN
                JAPANESE ->
                    script == Character.UnicodeScript.HIRAGANA ||
                        script == Character.UnicodeScript.KATAKANA ||
                        script == Character.UnicodeScript.HAN
                KOREAN -> script == Character.UnicodeScript.HANGUL
                CHINESE -> script == Character.UnicodeScript.HAN
            }
        }
    }

    private companion object {
        const val CACHE_BYTES = 24 * 1024 * 1024
        const val MAX_PIXELS = 40_000_000L
        const val MIN_PART = 1200
        const val MAX_PART = 2400
        const val MIN_SIZE = 32
        const val MIN_CONFIDENCE = 0.4

        /** So many letters of a script do not come from scribbles. */
        const val CLEAR = 60
        const val MIN_TEXT = 9f
        const val MAX_TEXT = 96f
        const val DOWNLOAD_TIME = 180_000L
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
