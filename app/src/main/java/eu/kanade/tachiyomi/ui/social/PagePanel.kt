package eu.kanade.tachiyomi.ui.social

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import androidx.core.graphics.createBitmap
import tachiyomi.decoder.ImageDecoder
import java.io.IOException

/** A page in parts that a phone can draw, because pages of a webtoon are longer than one picture may be. */
class PagePanel(val width: Int, val height: Int, val tiles: List<Tile>) {

    class Tile(val top: Int, val bitmap: Bitmap)

    /** Cuts [area] out. What is under [spoilers] is not in the picture at all, so nobody can bring it back. */
    fun cut(area: Rect, spoilers: List<Rect>): Bitmap {
        val panel = createBitmap(area.width(), area.height())
        val canvas = Canvas(panel)
        canvas.drawColor(Color.WHITE)
        canvas.translate(-area.left.toFloat(), -area.top.toFloat())
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        tiles.forEach { canvas.drawBitmap(it.bitmap, 0f, it.top.toFloat(), smooth) }
        spoilers.forEach { drawSpoiler(canvas, RectF(it)) }
        return panel
    }

    companion object {
        private const val TILE_HEIGHT = 2048
        private const val MAX_PIXELS = 12_000_000L

        fun drawSpoiler(canvas: Canvas, area: RectF) {
            canvas.drawRect(area, Paint().apply { color = 0xFF14162B.toInt() })
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFB9C0FF.toInt()
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
                textSize = 100f
            }
            paint.textSize = minOf(100f * area.width() * 0.8f / paint.measureText(LABEL), area.height() * 0.5f)
            val middle = area.centerY() - (paint.ascent() + paint.descent()) / 2
            canvas.drawText(LABEL, area.centerX(), middle, paint)
        }

        private const val LABEL = "SPOILER"

        fun of(bytes: ByteArray): PagePanel {
            return byRegion(bytes) ?: whole(bytes) ?: throw IOException("Not an image")
        }

        private fun byRegion(bytes: ByteArray): PagePanel? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val decoder = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    BitmapRegionDecoder.newInstance(bytes, 0, bytes.size)
                } else {
                    @Suppress("DEPRECATION")
                    BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false)
                }
            } catch (_: IOException) {
                null
            } ?: return null
            return try {
                val sample = sampleFor(decoder.width, decoder.height)
                var top = 0
                val tiles = (0 until decoder.height step TILE_HEIGHT * sample).map { start ->
                    val end = minOf(start + TILE_HEIGHT * sample, decoder.height)
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    val bitmap = decoder.decodeRegion(Rect(0, start, decoder.width, end), options) ?: return null
                    Tile(top, bitmap).also { top += bitmap.height }
                }
                PagePanel(tiles.first().bitmap.width, top, tiles)
            } catch (_: IllegalArgumentException) {
                null
            } finally {
                decoder.recycle()
            }
        }

        /** For kinds of pictures that Android cannot read in parts. */
        private fun whole(bytes: ByteArray): PagePanel? {
            val decoder = ImageDecoder.newInstance(bytes.inputStream()) ?: return null
            val bitmap = try {
                decoder.decode(sampleSize = sampleFor(decoder.width, decoder.height))
            } finally {
                decoder.recycle()
            } ?: return null
            val tiles = (0 until bitmap.height step TILE_HEIGHT).map { top ->
                Tile(top, Bitmap.createBitmap(bitmap, 0, top, bitmap.width, minOf(TILE_HEIGHT, bitmap.height - top)))
            }
            return PagePanel(bitmap.width, bitmap.height, tiles)
        }

        internal fun sampleFor(width: Int, height: Int): Int {
            var sample = 1
            while (width.toLong() * height / (sample * sample) > MAX_PIXELS) sample *= 2
            return sample
        }
    }
}
