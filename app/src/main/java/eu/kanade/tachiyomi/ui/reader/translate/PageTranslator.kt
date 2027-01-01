package eu.kanade.tachiyomi.ui.reader.translate

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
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
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import logcat.LogPriority
import okio.Buffer
import okio.ByteString
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.core.common.util.system.logcat
import tachiyomi.decoder.ImageDecoder
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

/**
 * Where a page comes from, which tells its language.
 *
 * @property chapter pages with the same number are in the same language.
 * @property group name of the translators of the chapter.
 * @property language language of the source, such as "ja" or "all".
 */
data class PageOrigin(val chapter: Long, val group: String?, val language: String?)

/**
 * Writes the translation over the text of a page. The text is always read on the phone. Translating it happens online,
 * or on the phone when the user wants that.
 */
@Inject
@SingleIn(AppScope::class)
class PageTranslator(
    private val preferences: ReaderPreferences,
    private val online: OnlineTranslator,
    private val saved: TranslationCache,
) {

    private val pages = Semaphore(2)

    // One very long strip at a time, because it takes a lot of memory
    private val strips = Mutex()

    // Pages that are not on the screen yet leave room for the one that is
    private val ahead = Mutex()
    private val waiting = MutableStateFlow(0)
    private val working = ConcurrentHashMap<String, Mutex>()
    private val done = object : LruCache<String, TranslatedPage>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: TranslatedPage) = value.image.size.coerceAtLeast(1)
    }
    private val recognizers = ConcurrentHashMap<Script, TextRecognizer>()

    // The second look at a page runs next to the first one
    private val secondRecognizers = ConcurrentHashMap<Script, TextRecognizer>()

    /** As many as there are readers. */
    private val looksAtOnce = Semaphore(2)
    private val turn = AtomicInteger()

    /** Languages of chapters that had to be guessed. */
    private val guessed = ConcurrentHashMap<Long, String>()

    private val phone = Mutex()
    private var translator: Pair<String, Translator>? = null

    @Volatile
    private var onlineAgainAt = 0L

    /** Counts how often the phone stood in for the online translator. Those pages can still get better. */
    private val standIns = AtomicInteger()

    /** Changes with everything that makes a page look different. */
    fun settings(): String = listOf(
        preferences.translateEngine.get(),
        preferences.translateTextSize.get(),
        preferences.translateFrom.get(),
        targetLanguage(),
        preferences.translateGlossary.get().hashCode(),
        preferences.translateCasual.get(),
        // A new version may translate better
        BuildConfig.VERSION_CODE,
    ).joinToString(" ")

    /** Whether [translate] has the answer for this page already. */
    fun isKnown(page: ByteString): Boolean = key(page).let { done[it] != null || saved.has(it) }

    private fun key(page: ByteString) = "${settings()} ${page.md5().hex()}"

    /**
     * Returns the page with its text translated, or null when there is nothing to translate.
     *
     * @throws UnreadableLanguageException when the comic has letters that the phone cannot read.
     */
    suspend fun translate(page: ByteString, origin: PageOrigin): TranslatedPage? {
        waiting.update { it + 1 }
        try {
            return find(page, origin)
        } finally {
            waiting.update { it - 1 }
        }
    }

    private suspend fun find(page: ByteString, origin: PageOrigin): TranslatedPage? {
        if (ImageUtil.isAnimatedAndSupported(Buffer().write(page))) return null
        val key = key(page)
        // Someone may be busy with this page already
        val result = done[key] ?: working.computeIfAbsent(key) { Mutex() }.withLock {
            try {
                done[key] ?: withContext(Dispatchers.IO) { saved.get(key) }?.also { done.put(key, it) }
                    ?: pages.withPermit { withContext(Dispatchers.Default) { render(page, origin, key) } }
            } finally {
                working.remove(key)
            }
        }
        return result.takeIf { it.image.size > 0 }
    }

    private suspend fun render(page: ByteString, origin: PageOrigin, key: String): TranslatedPage {
        val before = standIns.get()
        val start = SystemClock.elapsedRealtime()
        val result = try {
            render(page, origin) ?: TranslatedPage.NOTHING
        } catch (e: OutOfMemoryError) {
            // The page can still be read without a translation
            throw IOException("The page is too large to translate", e)
        }
        logcat { "Translated a page in ${SystemClock.elapsedRealtime() - start} ms" }
        done.put(key, result)
        if (standIns.get() == before) withContext(Dispatchers.IO) { saved.put(key, result) }
        return result
    }

    /** Has the translation of [page] ready for when it is shown. */
    suspend fun translateAhead(page: ByteString, origin: PageOrigin) {
        ahead.withLock {
            // The page that someone looks at gets the whole phone for itself
            waiting.first { it == 0 }
            find(page, origin)
        }
    }

    fun targetLanguage(): String {
        preferences.translateTo.get().takeIf { it.isNotEmpty() }?.let { return it }
        val locale = AppCompatDelegate.getApplicationLocales()[0] ?: Locale.getDefault()
        return TranslateLanguage.fromLanguageTag(locale.toLanguageTag().substringBefore('-'))
            ?: TranslateLanguage.ENGLISH
    }

    private suspend fun render(page: ByteString, origin: PageOrigin): TranslatedPage? {
        val target = targetLanguage()
        val language = ComicLanguage.find(preferences.translateFrom.get(), origin.group, origin.language)
            ?: guessed[origin.chapter]
        if (language != null && isSame(language, target)) return null
        val script = language?.let(ComicLanguage::scriptOf)

        val (width, height) = size(page)
        if (width.toLong() * height > LONG_STRIP) {
            return strips.withLock { render(page, origin.chapter, language, script, target) }
        }
        return render(page, origin.chapter, language, script, target)
    }

    private fun isSame(language: String, other: String) =
        language.substringBefore('-').equals(other.substringBefore('-'), ignoreCase = true)

    private suspend fun render(
        page: ByteString,
        chapter: Long,
        language: String?,
        knownScript: Script?,
        target: String,
    ): TranslatedPage? {
        val bitmap = decode(page) ?: return null
        try {
            val (script, lines) = read(bitmap, knownScript)
            val sentences = group(bitmap, script, lines)
            if (sentences.isEmpty()) return null
            val regions = sentences.flatten()

            val from = language ?: guess(script, regions, chapter)
            if (from != null && isSame(from, target)) return null

            val translations = translateAll(sentences, script, from, target) ?: return null
            currentCoroutineContext().ensureActive()

            val changed = regions.zip(translations)
                .filter { (region, text) -> text.isNotBlank() && !text.trim().equals(region.text, ignoreCase = true) }
            if (changed.isEmpty()) return null
            val notes = changed.map { (region, text) -> place(bitmap, region, regions, text.trim()) }
            val texts = changed.map { (region, text) ->
                BubbleText(region.left, region.top, region.right, region.bottom, region.text, text.trim())
            }
            // All old text goes first, so that nothing covers a translation
            val canvas = Canvas(bitmap)
            notes.forEach { it.cover(canvas) }
            notes.forEach { it.write(canvas) }
            val output = Buffer()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output.outputStream())
            return TranslatedPage(output.readByteString(), PageTexts(bitmap.width, bitmap.height, texts))
        } finally {
            bitmap.recycle()
        }
    }

    private fun size(page: ByteString): Pair<Int, Int> {
        val bytes = page.toByteArray()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        return bounds.outWidth to bounds.outHeight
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

    /** Translations for all pieces of the [sentences], in the same order. */
    private suspend fun translateAll(
        sentences: List<List<TextRegion>>,
        script: Script,
        from: String?,
        to: String,
    ): List<String>? {
        val isSpanish = from?.substringBefore('-') == "es"
        val isEnglish = from?.substringBefore('-') == "en"
        fun textOf(region: TextRegion): String {
            if (script != Script.LATIN) return region.text
            return TextRegion.lowerCapitals(
                if (isSpanish) TextRegion.openMarks(region.text) else region.text,
                isEnglish,
            )
        }

        // A sentence that goes on in the next bubble is translated with it, one line for each
        val texts = sentences.map { pieces -> pieces.joinToString("\n", transform = ::textOf) }
        val answers = translate(texts, from, to)?.map { it.trim().lines() } ?: return null
        val mixedUp = sentences.zip(answers).filter { (pieces, lines) -> pieces.size > 1 && pieces.size != lines.size }
            .flatMap { it.first }
        val apart = if (mixedUp.isEmpty()) {
            emptyMap()
        } else {
            mixedUp.zip(translate(mixedUp.map(::textOf), from, to) ?: return null).toMap()
        }
        return sentences.zip(answers).flatMap { (pieces, lines) ->
            pieces.mapIndexed { index, piece ->
                val answer = apart[piece] ?: if (pieces.size == 1) lines.joinToString(" ") else lines[index]
                Wording.polish(piece.text, answer, to, preferences.translateCasual.get())
            }
        }
    }

    /** The texts of the speech bubbles in [lines]. Texts of bubbles that run into each other are together in a list. */
    private suspend fun group(bitmap: Bitmap, script: Script, lines: List<TextRegion>): List<List<TextRegion>> {
        val finder = BubbleFinder(bitmap.width, bitmap.height) { box ->
            IntArray(box.width * box.height).also {
                bitmap.getPixels(it, 0, box.width, box.left, box.top, box.width, box.height)
            }
        }
        fun merge(lines: List<TextRegion>): List<TextRegion> {
            // Drawn sounds and scribbles are read as nonsense. Inside of a bubble there is hardly any of that.
            val inBubbles = lines.map { it.copy(bubble = synchronized(finder) { finder.find(it) }) }
                .filter { it.confidence >= if (it.bubble != null) MIN_BUBBLE_CONFIDENCE else MIN_CONFIDENCE }
            val sentences = if (script == Script.JAPANESE) TextRegion.withoutReadings(inBubbles) else inBubbles
            return TextRegion.merge(sentences, isRightToLeft = script.hasColumns)
        }

        fun TextRegion.sureness() = lines.ifEmpty { listOf(this) }.minOf { it.confidence }

        fun letters(regions: List<TextRegion>) = regions.sumOf { region -> region.text.count { it.isLetter() } }

        val looks = AtomicInteger(MAX_LOOKS)

        /** Capital letters like R and B get mixed up when they are small. */
        suspend fun readAgain(region: TextRegion, looker: Together<Look, List<TextRegion>>): TextRegion {
            val size = (CLEAR_LETTERS * 1.5f / region.lineHeight).coerceAtLeast(1.5f)
            suspend fun read(size: Float) =
                merge(looker.ask(Look(region.box.grown(region.lineHeight / 2), size)))
                    .singleOrNull { it.bubble === region.bubble }
            val again = read(size) ?: return region
            val third = if (SecondReading.isInDoubt(region.text, again.text)) read(size * THIRD_SIZE) else null
            val text = SecondReading.merge(region.text, again.text, third?.text)
            if (text != region.text) logcat { "Read again: ${region.text} -> $text" }
            return when (text) {
                region.text -> region
                again.text -> again
                else -> region.copy(text = text)
            }
        }

        suspend fun complete(region: TextRegion, looker: Together<Look, List<TextRegion>>): List<TextRegion> {
            val missing = region.bubble?.missing(region).orEmpty()
            if (missing.isEmpty() || looks.getAndDecrement() <= 0) return listOf(region)
            val area = missing.fold(region.box, Box::plus).grown(region.lineHeight)
            val again = merge(looker.ask(Look(area, CLEAR_LETTERS / region.lineHeight)))
                .filter { it.bubble === region.bubble }
            val best = if (letters(again) > letters(listOf(region))) again else listOf(region)

            // A short word that is still not found gets a look by itself
            val rest = best.singleOrNull()?.let { it.bubble?.missing(it) }.orEmpty()
            if (rest.isEmpty() || looks.getAndDecrement() <= 0) return best
            val found = best.flatMap { part -> part.lines.ifEmpty { listOf(part) } }
            val word = rest.reduce(Box::plus).grown(region.lineHeight)
            val extra = looker.ask(Look(word, CLEAR_LETTERS * 1.5f / region.lineHeight))
                .filter { line -> line.confidence >= MIN_CONFIDENCE && found.none { it.touches(line) } }
            return if (extra.isEmpty()) best else merge(found + extra.map { it.copy(block = -1) })
        }

        val merged = merge(lines)
        val unsure = merged.indices
            .filter { script == Script.LATIN && merged[it].bubble != null && merged[it].sureness() < SURE }
            .take(MAX_SECOND_READINGS)
            .toSet()
        // The bubbles do not need each other, so they are read together
        val looker = Together<Look, List<TextRegion>>(merged.size) { lookAgain(bitmap, script, it) }
        val readings = coroutineScope {
            merged.mapIndexed { index, region ->
                async {
                    complete(if (index in unsure) readAgain(region, looker) else region, looker).also { looker.leave() }
                }
            }.awaitAll()
        }
        val sentences = readings.flatten()
            .map { region ->
                TextRegion.split(region, isRightToLeft = script.hasColumns)
                    .map { it.copy(text = TextRegion.clean(it.text, hasSpaces = script.hasSpaces)) }
                    .filter { piece ->
                        // One character can be a word, but not one letter
                        val least = if (script == Script.LATIN || piece.bubble == null) 2 else 1
                        piece.text.count { it.isLetter() } >= least && !TextRegion.isAddress(piece.text)
                    }
            }
        // A few letters can be read twice, once in the bubble and once as a text by itself
        val all = sentences.flatten()
        return sentences.map { pieces -> pieces.filterNot { piece -> all.any { piece.isRepeatedBy(it) } } }
            .filter { it.isNotEmpty() }
    }

    /** A part of the page to read by itself, [size] times larger. */
    private class Look(val box: Box, val size: Float)

    /** A [picture] of a part of the page that starts at [left] and [top], and is [scale] times larger. */
    private class Part(val picture: Bitmap, val left: Int, val top: Int, val scale: Float)

    /** Reads parts of the page by themselves, which finds words that were overlooked on the whole page. */
    private suspend fun lookAgain(bitmap: Bitmap, script: Script, looks: List<Look>): List<List<TextRegion>> {
        currentCoroutineContext().ensureActive()
        val found = MutableList(looks.size) { emptyList<TextRegion>() }
        val parts = mutableMapOf<Int, Part>()
        try {
            looks.forEachIndexed { index, look -> cut(bitmap, look)?.let { parts[index] = it } }
            val places = Sheet.pack(parts.values.map { it.picture.width to it.picture.height })
            coroutineScope {
                parts.entries.zip(places).groupBy { it.second.sheet }.values.map { sheet ->
                    async {
                        val pictures = sheet.map { (entry, place) -> entry.value to place }
                        sheet.zip(readSheet(bitmap, script, pictures)) { (entry, _), lines -> found[entry.key] = lines }
                    }
                }.awaitAll()
            }
        } finally {
            parts.values.forEach { if (it.picture !== bitmap) it.picture.recycle() }
        }
        return found
    }

    private fun cut(bitmap: Bitmap, look: Look): Part? {
        val left = look.box.left.coerceAtLeast(0)
        val top = look.box.top.coerceAtLeast(0)
        val width = look.box.right.coerceAtMost(bitmap.width) - left
        val height = look.box.bottom.coerceAtMost(bitmap.height) - top
        val scale = look.size.coerceIn(1f, 4f)
            .coerceAtMost(MAX_PART.toFloat() / maxOf(width, height))
        if (minOf(width, height) * scale < MIN_SIZE) return null
        val matrix = Matrix().apply { setScale(scale, scale) }
        return Part(Bitmap.createBitmap(bitmap, left, top, width, height, matrix, true), left, top, scale)
    }

    /** The lines of each of the [parts], which are read as one picture. */
    private suspend fun readSheet(
        bitmap: Bitmap,
        script: Script,
        parts: List<Pair<Part, Sheet.Place>>,
    ): List<List<TextRegion>> = looksAtOnce.withPermit {
        val sheet = Bitmap.createBitmap(
            parts.maxOf { (part, place) -> place.left + part.picture.width },
            parts.maxOf { (part, place) -> place.top + part.picture.height },
            Bitmap.Config.ARGB_8888,
        )
        val text = try {
            val canvas = Canvas(sheet)
            canvas.drawColor(Color.WHITE)
            parts.forEach { (part, place) ->
                canvas.drawBitmap(part.picture, place.left.toFloat(), place.top.toFloat(), null)
            }
            val readers = if (turn.getAndIncrement() % 2 == 0) recognizers else secondRecognizers
            withContext(NonCancellable) {
                readers.computeIfAbsent(script, ::open).process(InputImage.fromBitmap(sheet, 0)).await()
            }
        } finally {
            sheet.recycle()
        }
        val areas = parts.map { (part, place) ->
            val picture = part.picture
            Rect(place.left, place.top, place.left + picture.width, place.top + picture.height)
                .apply { inset(-Sheet.GAP / 2, -Sheet.GAP / 2) }
        }
        val lines = text.textBlocks.flatMapIndexed { index, block -> block.lines.map { index to it } }
        // Words of two bubbles that were taken for one line are of no use, so those are read one by one
        val isMixed = areas.map { area ->
            lines.any { (_, line) -> line.boundingBox?.let { Rect.intersects(it, area) && !area.contains(it) } == true }
        }
        parts.mapIndexed { number, (part, place) ->
            if (isMixed[number] && parts.size > 1) return@mapIndexed null
            lines.filter { (_, line) -> line.boundingBox?.let(areas[number]::contains) == true }
                .mapNotNull { (index, line) ->
                    val x = part.left - place.left / part.scale
                    val y = part.top - place.top / part.scale
                    line.toRegion(script, x, y, part.scale, bitmap, index)
                }
        }
    }.mapIndexed { number, lines ->
        lines ?: readSheet(bitmap, script, listOf(parts[number].first to Sheet.Place(0, 0, 0))).single()
    }

    /** @param known the letters of the comic, or null to find out. */
    private suspend fun read(bitmap: Bitmap, known: Script?): Pair<Script, List<TextRegion>> {
        val found = (if (known != null) listOf(known) else Script.entries).associateWith { mutableListOf<TextRegion>() }
        fun score(script: Script) =
            ComicLanguage.score(script, found.getValue(script).joinToString("") { it.text })

        // Long strips are read in overlapping parts, because small letters get lost when they are read at once
        val step = (bitmap.width * 2).coerceIn(MIN_PART, MAX_PART)
        var scripts = found.keys
        var top = 0
        while (top < bitmap.height) {
            currentCoroutineContext().ensureActive()
            // Latin letters need only one look, so the second reader can take the next part
            val tops = listOf(top, top + step)
                .filter { it < bitmap.height }
                .take(if (scripts.singleOrNull() == Script.LATIN) 2 else 1)
            val now = scripts
            // The picture has to stay until the reading ends, even when nobody waits for it any more
            val texts = withContext(NonCancellable) {
                tops.mapIndexed { index, start ->
                    async { read(bitmap, start, step, now, if (index == 0) recognizers else secondRecognizers) }
                }.awaitAll()
            }
            texts.forEach { part -> part.forEach { (script, regions) -> found.getValue(script) += regions } }
            top += step * tops.size
            if (scripts.size > 1) {
                // Once there is enough text to know the script, the rest of the strip needs only that one
                val best = scripts.maxBy(::score)
                if (score(best) >= CLEAR) scripts = setOf(best)
            }
        }
        val best = scripts.maxBy(::score)
        // The second look was only taken when the script was known from the start
        if (known == null && best != Script.LATIN && score(best) > 0) return read(bitmap, best)
        return best to found.getValue(best)
    }

    private suspend fun read(
        bitmap: Bitmap,
        top: Int,
        step: Int,
        scripts: Set<Script>,
        readers: ConcurrentHashMap<Script, TextRecognizer>,
    ): Map<Script, List<TextRegion>> {
        val overlap = step / 4
        val from = (top - overlap).coerceAtLeast(0)
        val to = (top + step + overlap).coerceAtMost(bitmap.height)
        if (to - from < MIN_SIZE || bitmap.width < MIN_SIZE) return emptyMap()
        val isWhole = from == 0 && to == bitmap.height
        val part = if (isWhole) bitmap else bitmap.part(from, to)
        try {
            val scale = (CLEAR_WIDTH / part.width).coerceIn(1f, if (isWhole) 2f else 1.25f)
            // Some bubbles are only found in one size, above all those with Asian letters
            val single = scripts.singleOrNull()?.takeIf { it != Script.LATIN }
            return coroutineScope {
                val second = single?.let {
                    async {
                        look(
                            part,
                            it,
                            scale * SECOND_SIZE,
                            secondRecognizers,
                            bitmap,
                            from,
                            (top / step * 2 + 1) * BLOCKS,
                        )
                    }
                }
                // They all start at once, which is faster than one after the other
                val first = scripts.map { script ->
                    async { script to look(part, script, scale, readers, bitmap, from, top / step * 2 * BLOCKS) }
                }.awaitAll().toMap()
                val extra = second?.await().orEmpty()
                first.mapValues { (_, lines) ->
                    val overlooked = extra.filter { line ->
                        line.confidence >= MIN_CONFIDENCE && lines.none { it.touches(line) }
                    }
                    (lines + overlooked)
                        .filter { it.centerY in top until top + step && it.width > 0 && it.height > 0 }
                }
            }
        } finally {
            if (part !== bitmap) part.recycle()
        }
    }

    /** Reads [part], which starts at [offset] on the page, in another size. */
    private suspend fun look(
        part: Bitmap,
        script: Script,
        scale: Float,
        readers: ConcurrentHashMap<Script, TextRecognizer>,
        bitmap: Bitmap,
        offset: Int,
        block: Int,
    ): List<TextRegion> {
        val width = (part.width * scale).toInt()
        val height = (part.height * scale).toInt()
        val picture = if (minOf(width, height) <
            MIN_SIZE
        ) {
            part
        } else {
            Bitmap.createScaledBitmap(part, width, height, true)
        }
        try {
            val text = readers.computeIfAbsent(script, ::open).process(InputImage.fromBitmap(picture, 0)).await()
            val size = picture.width.toFloat() / part.width
            return text.textBlocks.flatMapIndexed { index, found ->
                found.lines.mapNotNull { it.toRegion(script, 0f, offset.toFloat(), size, bitmap, block + index) }
            }
        } finally {
            if (picture !== part) picture.recycle()
        }
    }

    /** @param x and [y] are where the picture that was read starts on the page, and [scale] is how much larger it is. */
    private fun Text.Line.toRegion(
        script: Script,
        x: Float,
        y: Float,
        scale: Float,
        bitmap: Bitmap,
        block: Int,
    ): TextRegion? {
        val box = boundingBox ?: return null
        // Slanted titles and sounds are part of the drawing. Straight text over them would only hide it.
        if (!script.hasColumns && abs(angle) > MAX_ANGLE) return null
        return TextRegion(
            left = (x + box.left / scale).toInt().coerceIn(0, bitmap.width),
            top = (y + box.top / scale).toInt().coerceIn(0, bitmap.height),
            right = (x + box.right / scale).toInt().coerceIn(0, bitmap.width),
            bottom = (y + box.bottom / scale).toInt().coerceIn(0, bitmap.height),
            text = text,
            lineHeight = ((if (script.hasColumns) minOf(box.width(), box.height()) else box.height()) / scale).toInt(),
            block = block,
            confidence = confidence,
        )
    }

    /** The text is read from full colours only. */
    private fun Bitmap.part(from: Int, to: Int): Bitmap {
        val part = Bitmap.createBitmap(this, 0, from, width, to - from)
        if (part.config == Bitmap.Config.ARGB_8888) return part
        return part.copy(Bitmap.Config.ARGB_8888, false).also { part.recycle() }
    }

    private fun open(script: Script): TextRecognizer = TextRecognition.getClient(
        when (script) {
            Script.LATIN -> TextRecognizerOptions.DEFAULT_OPTIONS
            Script.JAPANESE -> JapaneseTextRecognizerOptions.Builder().build()
            Script.KOREAN -> KoreanTextRecognizerOptions.Builder().build()
            Script.CHINESE -> ChineseTextRecognizerOptions.Builder().build()
        },
    )

    /** Finds the language out of the text. The answer counts for the whole chapter when there is enough of it. */
    private suspend fun guess(script: Script, regions: List<TextRegion>, chapter: Long): String? {
        val text = regions.joinToString("\n") { TextRegion.lowerCapitals(it.text) }
        val language = when (script) {
            Script.JAPANESE -> TranslateLanguage.JAPANESE
            Script.KOREAN -> TranslateLanguage.KOREAN
            Script.CHINESE -> TranslateLanguage.CHINESE
            Script.LATIN -> {
                val identifier = LanguageIdentification.getClient()
                val detected = try {
                    identifier.identifyLanguage(text).await()
                } finally {
                    identifier.close()
                }
                // "ru-Latn" is Russian in Latin letters, which is a wrong guess in a comic
                detected.takeUnless { it == "und" || it.endsWith("-Latn") }
            }
        }
        if (language != null && ComicLanguage.score(script, text) >= CLEAR) guessed[chapter] = language
        return language
    }

    /** @param from null when it is not known, which only the online translator can handle. */
    private suspend fun translate(texts: List<String>, from: String?, to: String): List<String>? {
        if (preferences.translateEngine.get() == ReaderPreferences.TranslateEngine.PHONE) {
            return from?.let { translateOnPhone(texts, it, to) }
        }
        var error: Exception? = null
        if (SystemClock.elapsedRealtime() >= onlineAgainAt) {
            try {
                return translateOnline(texts, from ?: "auto", to)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                logcat(LogPriority.WARN, e) { "Cannot translate online" }
                onlineAgainAt = SystemClock.elapsedRealtime() + ONLINE_PAUSE
                error = e
            }
        }
        // Without a connection the languages that are on the phone still work
        if (from != null && isOnPhone(from) && isOnPhone(to)) {
            standIns.incrementAndGet()
            return translateOnPhone(texts, from, to)
        }
        throw error ?: IllegalStateException("The online translator does not answer")
    }

    private suspend fun translateOnline(texts: List<String>, from: String, to: String): List<String> = coroutineScope {
        val glossary = glossary()
        // Only texts with such a word are sent as HTML, where the words can be marked
        val (marked, plain) = texts.partition(glossary::isIn)
        if (marked.isEmpty()) return@coroutineScope online.translate(texts, from, to)
        val others = async { if (plain.isEmpty()) emptyList() else online.translate(plain, from, to) }
        val answers = marked.zip(
            online.translate(marked.map(glossary::mark), from, to, isHtml = true).map(Glossary::unmark),
        ).toMap() + plain.zip(others.await())
        texts.map(answers::getValue)
    }

    private fun glossary() = Glossary(Glossary.parse(preferences.translateGlossary.get()))

    private suspend fun isOnPhone(language: String): Boolean {
        val tag = TranslateLanguage.fromLanguageTag(language.substringBefore('-')) ?: return false
        if (tag == TranslateLanguage.ENGLISH) return true
        return RemoteModelManager.getInstance().isModelDownloaded(TranslateRemoteModel.Builder(tag).build()).await()
    }

    private suspend fun translateOnPhone(texts: List<String>, from: String, to: String): List<String> {
        val source = TranslateLanguage.fromLanguageTag(from.substringBefore('-'))
            ?: throw UnreadableLanguageException(from)
        val glossary = glossary()
        val isEnglish = source == TranslateLanguage.ENGLISH
        return phone.withLock {
            val translator = translator(source, to)
            texts.map { text ->
                // The lines belong to different bubbles
                glossary.replace(if (isEnglish) Slang.expand(text) else text).lines().map { line ->
                    (if (isEnglish) Slang.sentences(line) else listOf(line)).map { translator.translate(it) }
                }
            }.map { lines -> lines.map { line -> line.map { it.await() }.joinToString(" ") }.joinToString("\n") }
        }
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

    /** A translation with its place on the page. [covers] hide the old text. */
    private class Note(
        private val covers: List<RectF>,
        private val radius: Float,
        private val color: Int,
        private val layout: StaticLayout,
        private val left: Float,
        private val top: Float,
    ) {
        fun cover(canvas: Canvas) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = color }
            covers.forEach { canvas.drawRoundRect(it, radius, radius, paint) }
        }

        fun write(canvas: Canvas) = canvas.withTranslation(left, top) { layout.draw(this) }
    }

    private fun place(bitmap: Bitmap, region: TextRegion, all: List<TextRegion>, text: String): Note {
        val margin = region.margin(all)
        val largest = region.lineHeight * 1.1f * preferences.translateTextSize.get().scale
        // Large pages are shown smaller, so their text has to be larger to be read
        val smallest = (bitmap.width / 85f).coerceIn(MIN_TEXT, MAX_TEXT)
        fun RectF.onPage() = also { it.intersect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat()) }

        val bubble = region.bubble
        if (bubble != null) {
            val padding = region.lineHeight * 0.15f
            val others = all.filter { it !== region && it.bubble === bubble }.map { it.box }
            val (room, layout) = ROOM_PARTS.map { bubble.room(region.box, it, others) }.distinct().map { room ->
                val width = (room.width - padding * 2).toInt().coerceAtLeast(1)
                room to fit(text, bubble.color, width, room.height - padding * 2, largest, smallest)
            }.maxBy { (_, layout) -> layout.paint.textSize }
            val left = room.left + (room.width - layout.width) / 2
            val top = room.top + (room.height - layout.height) / 2
            val place = Box(left, top, left + layout.width, top + layout.height)
            // Words between the lines that nobody could read would only be in the way
            val gap = (region.lineHeight * 0.15f).coerceAtLeast(2f)
            val lines = region.lines.map { it.box }
            val rest = bubble.missing(region).filter { it in region.box.grown(region.lineHeight / 4) } +
                bubble.dots(region) +
                bubble.under(lines.map { it.grown(gap.toInt()) } + place, region.lineHeight) +
                listOfNotNull(place.shared(region.box))
            val covers = (lines + rest).map { box ->
                RectF(box.left - gap, box.top - gap, box.right + gap, box.bottom + gap).onPage()
            }
            return Note(
                covers = covers,
                radius = padding,
                color = bubble.color,
                layout = layout,
                left = left.toFloat(),
                top = top.toFloat(),
            )
        }

        val box = RectF(region.left - margin, region.top - margin, region.right + margin, region.bottom + margin)
            .onPage()
        val color = bitmap.colorAround(box)
        val width = (box.width() - margin).toInt().coerceAtLeast(1)
        val layout = fit(text, color, width, box.height(), largest, smallest)
        val top = box.centerY() - layout.height / 2f
        // Text that needs more room takes its background along
        val cover = RectF(box.left, minOf(box.top, top), box.right, maxOf(box.bottom, top + layout.height)).onPage()
        return Note(listOf(cover), margin * 2, color, layout, box.left + margin / 2, top)
    }

    /** The largest text that fits without a word being cut. */
    private fun fit(
        text: String,
        background: Int,
        width: Int,
        height: Float,
        largest: Float,
        smallest: Float,
    ): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (ColorUtils.calculateLuminance(background) > 0.4) Color.BLACK else Color.WHITE
            typeface = Typeface.DEFAULT_BOLD
        }
        val words = text.split(' ')
        var size = largest.coerceIn(smallest, MAX_TEXT)
        while (true) {
            paint.textSize = size
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .setLineSpacing(0f, 0.95f)
                .build()
            val isWhole = words.all { paint.measureText(it) <= width }
            // A word that is cut is harder to read than a small one
            if (size <= smallest && (isWhole || size <= smallest * 0.7f)) return layout
            if (isWhole && layout.height <= height) return layout
            size = if (size > smallest) (size * 0.92f).coerceAtLeast(smallest) else size * 0.92f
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
        return BubbleFinder.mostCommon(edge)
    }

    private companion object {
        const val CACHE_BYTES = 32 * 1024 * 1024
        const val MAX_PIXELS = 40_000_000L
        const val LONG_STRIP = 14_000_000L
        const val MIN_PART = 1200
        const val MAX_PART = 2400
        const val MIN_SIZE = 32
        const val MIN_CONFIDENCE = 0.4f
        const val MIN_BUBBLE_CONFIDENCE = 0.3f

        /** Below this some letters are likely wrong. */
        const val SURE = 0.9f

        /** So many bubbles of a page are read twice at most, to find other letters or overlooked words. */
        const val MAX_SECOND_READINGS = 14
        const val MAX_LOOKS = 8

        /** The third reading has to be in another size, or it makes the same mistakes. */
        const val THIRD_SIZE = 0.75f

        /** Pages of this width have the fewest overlooked bubbles, and the second look is this much smaller. */
        const val CLEAR_WIDTH = 1350f
        const val SECOND_SIZE = 0.65f

        /** Letters of this height are the easiest to read. */
        const val CLEAR_LETTERS = 40f

        /** More blocks than any part of a page has. */
        const val BLOCKS = 10_000

        /** In degrees. */
        const val MAX_ANGLE = 30f

        /** So many letters of a script do not come from scribbles. */
        const val CLEAR = 60
        const val MIN_TEXT = 9f
        const val MAX_TEXT = 96f
        const val DOWNLOAD_TIME = 180_000L
        const val ONLINE_PAUSE = 20_000L

        /** Parts of the height of the old text to start from, as round bubbles have more room in the middle. */
        val ROOM_PARTS = listOf(1f, 0.85f, 0.7f, 0.55f)
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
