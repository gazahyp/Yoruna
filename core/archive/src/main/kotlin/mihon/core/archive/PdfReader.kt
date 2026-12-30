package mihon.core.archive

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.OutputStream
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Turns the pages of a PDF file into pictures, one after the other because Android can't do two at once. */
class PdfReader(descriptor: ParcelFileDescriptor) : Closeable {
    private val renderer = PdfRenderer(descriptor)

    val pageCount: Int = renderer.pageCount

    /** Writes a page as a JPEG picture. */
    @Synchronized
    fun writePage(index: Int, output: OutputStream) {
        val picture = renderer.openPage(index).use { page ->
            // Sharp enough to zoom in, but never more than fits into the memory of a small phone
            val sharp = SHORT_SIDE / min(page.width, page.height)
            val scale = min(sharp, sqrt(MAX_PIXELS / (page.width.toDouble() * page.height)))
            val width = (page.width * scale).roundToInt().coerceAtLeast(1)
            val height = (page.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                // The paper isn't part of the page
                it.eraseColor(Color.WHITE)
                page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        }
        try {
            picture.compress(Bitmap.CompressFormat.JPEG, 90, output)
        } finally {
            picture.recycle()
        }
    }

    @Synchronized
    override fun close() {
        renderer.close()
    }
}

private const val SHORT_SIDE = 1600.0
private const val MAX_PIXELS = 16_000_000.0
