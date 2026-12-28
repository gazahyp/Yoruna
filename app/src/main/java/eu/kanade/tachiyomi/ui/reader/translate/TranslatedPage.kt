package eu.kanade.tachiyomi.ui.reader.translate

import kotlinx.serialization.Serializable
import okio.ByteString

/** What a bubble said, and what it says now. The place is in pixels of the page. */
@Serializable
data class BubbleText(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val original: String,
    val translation: String,
) {
    fun distanceTo(x: Float, y: Float): Float =
        maxOf(maxOf(left - x, x - right, 0f), maxOf(top - y, y - bottom, 0f))
}

/** A point on a picture of [width] x [height] pixels. */
data class PagePoint(val x: Float, val y: Float, val width: Int, val height: Int)

/** All bubbles of a page of [width] x [height] pixels. */
@Serializable
data class PageTexts(val width: Int, val height: Int, val texts: List<BubbleText>) {

    /**
     * The bubble at [point].
     *
     * @param isCropped the shown page lost its empty borders. How much went on which side is not known, so the nearest
     * bubble within that distance is taken.
     */
    fun at(point: PagePoint, isCropped: Boolean): BubbleText? {
        if (point.width <= 0 || point.height <= 0) return null
        val lostWidth = if (isCropped) (width - point.width).coerceAtLeast(0) / 2f else 0f
        val lostHeight = if (isCropped) (height - point.height).coerceAtLeast(0) / 2f else 0f
        val x = if (lostWidth > 0) point.x + lostWidth else point.x * width / point.width
        val y = if (lostHeight > 0) point.y + lostHeight else point.y * height / point.height
        val reach = width * REACH + maxOf(lostWidth, lostHeight)
        return texts.minByOrNull { it.distanceTo(x, y) }?.takeIf { it.distanceTo(x, y) <= reach }
    }
}

/** The bubble is larger than the text in it. */
private const val REACH = 0.03f

/** A page with its translation written on it. The [image] is empty when there was nothing to translate. */
class TranslatedPage(val image: ByteString, val texts: PageTexts) {
    companion object {
        val NOTHING = TranslatedPage(ByteString.EMPTY, PageTexts(0, 0, emptyList()))
    }
}
