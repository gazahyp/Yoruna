package eu.kanade.tachiyomi.ui.social

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.presentation.util.toDurationString
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.saver.Image
import eu.kanade.tachiyomi.data.saver.ImageSaver
import eu.kanade.tachiyomi.data.saver.Location
import eu.kanade.tachiyomi.ui.journal.ReadingPace
import eu.kanade.tachiyomi.ui.journal.ReadingRecap
import eu.kanade.tachiyomi.util.system.toShareIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.core.common.i18n.pluralStringResource
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** Draws the pictures that the user shares: a comic with an opinion, and the reading profile. */
@Inject
@SingleIn(AppScope::class)
class ShareCards(
    private val context: Context,
    private val imageSaver: ImageSaver,
) {
    enum class Shape(val height: Int) {
        /** 4:5, which chats show whole. */
        Chat(1350),

        /** 9:16, the whole screen of a phone. */
        Story(1920),
    }

    suspend fun cover(manga: Manga): Bitmap? {
        val request = ImageRequest.Builder(context)
            .data(manga)
            .size(COVER_SIZE)
            .allowHardware(false)
            .build()
        return context.imageLoader.execute(request).image?.toBitmap()
    }

    /** @param score 0 when there is none. */
    suspend fun comic(cover: Bitmap?, title: String, score: Float, comment: String, shape: Shape): Bitmap {
        return withContext(Dispatchers.Default) {
            draw(shape, cover) {
                val texts = buildList {
                    add(text(title, size = 62f, isBold = true, maxLines = 2))
                    if (score > 0) add(score(score))
                    if (comment.isNotBlank()) {
                        add(text("\u201C${comment.trim()}\u201D", size = 42f, maxLines = 4, isItalic = true))
                    }
                }
                val gaps = GAP * texts.size
                val left = shape.height - FOOTER - 2 * MARGIN - texts.sumOf { it.height } - gaps
                val coverHeight = left.coerceIn(300, if (shape == Shape.Story) 960 else 780)
                stack(listOf(cover(cover, coverHeight)) + texts)
            }
        }
    }

    suspend fun profile(name: String, profile: ReadingProfile.Profile, covers: List<Bitmap?>, shape: Shape): Bitmap {
        return withContext(Dispatchers.Default) {
            draw(shape, covers.firstOrNull()) {
                val none = context.stringResource(MR.strings.not_applicable)
                val heading = name.ifBlank { context.stringResource(MR.strings.social_profile_card) }
                val blocks = buildList {
                    add(text(heading, size = 76f, isBold = true, maxLines = 1))
                    if (name.isNotBlank()) {
                        add(text(context.stringResource(MR.strings.social_profile_card), 38f, color = SOFT))
                    }
                    add(
                        numbers(
                            profile.readDuration.milliseconds.inWholeMinutes.minutes.toDurationString(context, none) to
                                context.stringResource(MR.strings.social_card_time),
                            profile.readCount.toString() to context.stringResource(MR.strings.social_card_chapters),
                        ),
                    )
                    add(
                        numbers(
                            profile.entries.size.toString() to context.stringResource(MR.strings.social_card_comics),
                            profile.finishedCount.toString() to context.stringResource(MR.strings.social_card_finished),
                        ),
                    )
                    val record = maxOf(profile.progress.record, profile.progress.streak)
                    if (record > 0) {
                        val days = context.pluralStringResource(MR.plurals.day, record, record)
                        add(text(context.stringResource(MR.strings.social_card_record, days), 42f, isBold = true))
                    }
                    if (covers.isNotEmpty()) {
                        add(text(context.stringResource(MR.strings.social_card_favourites), 38f, color = SOFT))
                        add(covers(covers, if (shape == Shape.Story) 440 else 320))
                    }
                    val genres = profile.genres.take(3)
                    if (genres.isNotEmpty()) add(text(genres.joinToString(" \u2022 "), 38f, maxLines = 1))
                }
                stack(blocks)
            }
        }
    }

    /** @param period such as "December 2026". */
    suspend fun recap(name: String, period: String, recap: ReadingRecap, covers: List<Bitmap?>, shape: Shape): Bitmap {
        return withContext(Dispatchers.Default) {
            draw(shape, covers.firstOrNull()) {
                val none = context.stringResource(MR.strings.not_applicable)
                val time = ReadingPace.toMinutes(recap.millis).minutes.toDurationString(context, none)
                val run = context.pluralStringResource(MR.plurals.day, recap.longestRun, recap.longestRun)
                val blocks = buildList {
                    val heading = context.stringResource(MR.strings.recap_card)
                    add(text(if (name.isBlank()) heading else "$heading \u2022 $name", 38f, color = SOFT))
                    add(text(period, size = 76f, isBold = true, maxLines = 1))
                    add(
                        numbers(
                            time to context.stringResource(MR.strings.social_card_time),
                            recap.chapters.toString() to context.stringResource(MR.strings.social_card_chapters),
                        ),
                    )
                    add(
                        numbers(
                            recap.comics.size.toString() to context.stringResource(MR.strings.social_card_comics),
                            recap.days.toString() to context.stringResource(MR.strings.recap_card_days),
                        ),
                    )
                    if (recap.longestRun > 1) {
                        add(text(context.stringResource(MR.strings.recap_card_run, run), 42f, isBold = true))
                    }
                    if (covers.isNotEmpty()) {
                        add(text(context.stringResource(MR.strings.recap_card_top), 38f, color = SOFT))
                        add(covers(covers, if (shape == Shape.Story) 440 else 300))
                        add(text(recap.comics.first().title, 38f, maxLines = if (shape == Shape.Story) 2 else 1))
                    }
                }
                stack(blocks)
            }
        }
    }

    suspend fun share(picture: Bitmap, name: String): Intent {
        return withContext(Dispatchers.IO) {
            imageSaver.save(Image.Cover(picture, name, Location.Cache)).toShareIntent(context)
        }
    }

    suspend fun save(picture: Bitmap, name: String) {
        withContext(Dispatchers.IO) {
            imageSaver.save(Image.Cover(picture, name, Location.Pictures.create()))
        }
    }

    private class Block(val height: Int, val draw: Canvas.() -> Unit)

    private inner class Scope(val canvas: Canvas, val shape: Shape) {

        /** Puts the blocks under each other, in the middle of the space above the name of the app. */
        fun stack(blocks: List<Block>) {
            val height = blocks.sumOf { it.height } + GAP * (blocks.size - 1)
            var y = ((shape.height - FOOTER - height) / 2f).coerceAtLeast(MARGIN / 2f)
            blocks.forEach { block ->
                canvas.withTranslation(0f, y) { block.draw(this) }
                y += block.height + GAP
            }
        }

        fun text(
            text: String,
            size: Float,
            isBold: Boolean = false,
            isItalic: Boolean = false,
            maxLines: Int = 1,
            color: Int = Color.WHITE,
            width: Int = WIDTH - 2 * MARGIN,
            left: Float = MARGIN.toFloat(),
        ): Block {
            val style = when {
                isBold -> Typeface.BOLD
                isItalic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size
                this.color = color
                typeface = Typeface.create("sans-serif", style)
            }
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setLineSpacing(0f, 1.05f)
                .build()
            return Block(layout.height) { withTranslation(left, 0f) { layout.draw(this) } }
        }

        fun score(score: Float): Block {
            val number = if (score % 1f == 0f) score.toInt().toString() else score.toString()
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 54f
                color = Color.WHITE
                typeface = Typeface.DEFAULT_BOLD
            }
            val label = "$number/10"
            val textWidth = paint.measureText(label)
            val height = 96
            val width = textWidth + 60 + 16 + 2 * 40
            return Block(height) {
                val left = (WIDTH - width) / 2
                drawRoundRect(RectF(left, 0f, left + width, height.toFloat()), 48f, 48f, paintOf(ACCENT))
                drawPath(star(left + 40 + 28, height / 2f, 28f), paintOf(STAR))
                drawText(label, left + 40 + 60 + 16, height / 2f - (paint.ascent() + paint.descent()) / 2, paint)
            }
        }

        /** Two numbers next to each other, each in its own box. */
        fun numbers(vararg items: Pair<String, String>): Block {
            val gap = 28
            val width = (WIDTH - 2 * MARGIN - gap * (items.size - 1)) / items.size
            val height = 176
            val texts = items.mapIndexed { index, (number, label) ->
                val left = (MARGIN + index * (width + gap)).toFloat()
                Triple(
                    left,
                    text(number, 60f, isBold = true, width = width - 24, left = left + 12),
                    text(label, 34f, color = SOFT, width = width - 24, left = left + 12),
                )
            }
            return Block(height) {
                texts.forEach { (left, number, label) ->
                    drawRoundRect(RectF(left, 0f, left + width, height.toFloat()), 36f, 36f, paintOf(BOX))
                    val top = (height - number.height - label.height) / 2f
                    withTranslation(0f, top) { number.draw(this) }
                    withTranslation(0f, top + number.height) { label.draw(this) }
                }
            }
        }

        fun cover(cover: Bitmap?, height: Int): Block = covers(listOf(cover), height)

        fun covers(covers: List<Bitmap?>, height: Int): Block {
            val gap = 28
            val width = (height * 2 / 3).coerceAtMost((WIDTH - 2 * MARGIN - gap * (covers.size - 1)) / covers.size)
            var left = (WIDTH - width * covers.size - gap * (covers.size - 1)) / 2f
            return Block(height) {
                covers.forEach { cover ->
                    val place = RectF(left, 0f, left + width, height.toFloat())
                    drawRoundRect(place, 32f, 32f, paintOf(BOX))
                    if (cover != null) {
                        withClip(Path().apply { addRoundRect(place, 32f, 32f, Path.Direction.CW) }) {
                            drawCropped(cover, place)
                        }
                    }
                    left += width + gap
                }
            }
        }
    }

    private fun draw(shape: Shape, cover: Bitmap?, content: Scope.() -> Unit): Bitmap {
        val card = createBitmap(WIDTH, shape.height)
        val canvas = Canvas(card)
        val all = RectF(0f, 0f, WIDTH.toFloat(), shape.height.toFloat())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (cover == null) {
            paint.shader = LinearGradient(0f, 0f, 0f, all.bottom, ACCENT, DARK, Shader.TileMode.CLAMP)
            canvas.drawRect(all, paint)
        } else {
            // Made very small and big again, which blurs it on every version of Android
            val blurred = cover.scale(24, 36).scale(240, 360)
            canvas.drawCropped(blurred, all)
            paint.shader = LinearGradient(
                0f,
                0f,
                0f,
                all.bottom,
                Color.argb(130, 8, 10, 24),
                Color.argb(225, 8, 10, 24),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(all, paint)
        }
        Scope(canvas, shape).content()
        canvas.drawFooter(shape)
        return card
    }

    private fun Canvas.drawFooter(shape: Shape) {
        val name = context.stringResource(MR.strings.app_name)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 40f
            color = Color.WHITE
            typeface = Typeface.DEFAULT_BOLD
        }
        val icon = 64
        val left = (WIDTH - icon - 14 - paint.measureText(name)) / 2
        val middle = shape.height - FOOTER / 2f - 10
        AppCompatResources.getDrawable(context, R.drawable.ic_yoruna)?.mutate()?.run {
            setTint(Color.WHITE)
            setBounds(
                left.roundToInt(),
                (middle - icon / 2).roundToInt(),
                left.roundToInt() + icon,
                (middle + icon / 2).roundToInt(),
            )
            draw(this@drawFooter)
        }
        drawText(name, left + icon + 14, middle - (paint.ascent() + paint.descent()) / 2, paint)
    }

    private fun Canvas.drawCropped(picture: Bitmap, place: RectF) {
        val scale = maxOf(place.width() / picture.width, place.height() / picture.height)
        val width = (place.width() / scale).roundToInt().coerceIn(1, picture.width)
        val height = (place.height() / scale).roundToInt().coerceIn(1, picture.height)
        val left = (picture.width - width) / 2
        val top = (picture.height - height) / 2
        drawBitmap(picture, Rect(left, top, left + width, top + height), place, SMOOTH)
    }

    private fun paintOf(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun star(x: Float, y: Float, radius: Float) = Path().apply {
        repeat(10) { index ->
            val angle = Math.toRadians(index * 36.0 - 90)
            val length = if (index % 2 == 0) radius else radius * 0.45f
            val px = x + (length * kotlin.math.cos(angle)).toFloat()
            val py = y + (length * kotlin.math.sin(angle)).toFloat()
            if (index == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }

    companion object {
        const val WIDTH = 1080
        const val MAX_COMMENT = 160
        private const val COVER_SIZE = 960
        private const val MARGIN = 80
        private const val GAP = 32
        private const val FOOTER = 150
        private const val ACCENT = 0xFF4256F4.toInt()
        private const val DARK = 0xFF0B0E24.toInt()
        private const val BOX = 0x26FFFFFF
        private const val SOFT = 0xCCFFFFFF.toInt()
        private const val STAR = 0xFFFFD54A.toInt()
        private val SMOOTH = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    }
}
