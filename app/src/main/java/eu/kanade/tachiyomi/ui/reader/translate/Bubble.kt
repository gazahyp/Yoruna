package eu.kanade.tachiyomi.ui.reader.translate

import kotlin.math.abs

/** A rectangle on a page, in pixels. The right and bottom edges are outside of it. */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top

    fun grown(by: Int) = Box(left - by, top - by, right + by, bottom + by)

    operator fun contains(other: Box) =
        other.left >= left && other.top >= top && other.right <= right && other.bottom <= bottom

    fun touches(other: Box) =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom

    /** The part that both have, or null. */
    fun shared(other: Box): Box? = if (!touches(other)) {
        null
    } else {
        Box(maxOf(left, other.left), maxOf(top, other.top), minOf(right, other.right), minOf(bottom, other.bottom))
    }

    /** Squared, and 0 inside of the box. */
    fun distanceTo(x: Int, y: Int): Int {
        val across = maxOf(left - x, x - right, 0)
        val down = maxOf(top - y, y - bottom, 0)
        return across * across + down * down
    }

    operator fun plus(other: Box) =
        Box(minOf(left, other.left), minOf(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom))
}

/**
 * The area of one colour around a text: the inside of its speech bubble, unless it [isOpen]. It is kept as a grid of
 * cells of [cell] pixels wide.
 */
class Bubble internal constructor(
    private val left: Int,
    private val top: Int,
    private val cell: Int,
    private val columns: Int,
    private val rows: Int,
    private val filled: BooleanArray,
    /** Whether the colour goes on without an end, so that this is not a bubble. */
    val isOpen: Boolean,
    val color: Int,
) {
    private fun isFilled(x: Int, y: Int) = x in 0 until columns && y in 0 until rows && filled[y * columns + x]

    /** Whether [region] stands in this area. Letters of the lines next to it may be in the way. */
    fun contains(region: TextRegion): Boolean {
        val ring = ring(region.box, region.lineHeight, left, top, cell)
        return ring.count { (x, y) -> isFilled(x, y) } >= ring.size * RING_PART
    }

    /** Everything inside that has another colour: letters and small drawings. */
    private val marks: List<Box> by lazy {
        val seen = filled.copyOf()
        val queue = IntArray(filled.size)
        fun fill(from: Int): Box? {
            var start = 0
            var end = 0
            queue[end++] = from
            seen[from] = true
            var box = Box(from % columns, from / columns, from % columns + 1, from / columns + 1)
            while (start < end) {
                val x = queue[start] % columns
                val y = queue[start++] / columns
                box += Box(x, y, x + 1, y + 1)
                for (nextY in y - 1..y + 1) {
                    for (nextX in x - 1..x + 1) {
                        if (nextX !in 0 until columns || nextY !in 0 until rows) continue
                        val next = nextY * columns + nextX
                        if (!seen[next]) {
                            seen[next] = true
                            queue[end++] = next
                        }
                    }
                }
            }
            // What reaches the edge is around the bubble, not in it
            return box.takeIf { it.left > 0 && it.top > 0 && it.right < columns && it.bottom < rows }
        }
        seen.indices.mapNotNull { index -> if (seen[index]) null else fill(index) }
            .map { Box(left + it.left * cell, top + it.top * cell, left + it.right * cell, top + it.bottom * cell) }
    }

    /** Marks as large as letters next to [region] that are not in its lines, so they were probably overlooked. */
    fun missing(region: TextRegion): List<Box> {
        val size = region.lineHeight
        val lines = region.lines.ifEmpty { listOf(region) }.map { it.box.grown(size / 3) }
        val near = region.box.grown(size * 3 / 2)
        return marks.filter { mark ->
            maxOf(mark.width, mark.height) >= size / 2 &&
                minOf(mark.width, mark.height) in size / 6..size * 2 &&
                maxOf(mark.width, mark.height) <= size * 8 &&
                mark in near && lines.none { mark in it }
        }
    }

    /** Dots, commas and the like right next to [region], which are left over when only its words are covered. */
    fun dots(region: TextRegion): List<Box> {
        val near = region.box.grown(region.lineHeight)
        return marks.filter { maxOf(it.width, it.height) <= region.lineHeight * 3 / 2 && it in near }
    }

    /** Letters that nobody could read in one of the [places], which would be hidden only in part. */
    fun under(places: List<Box>, lineHeight: Int): List<Box> =
        marks.filter { mark -> maxOf(mark.width, mark.height) <= lineHeight * 2 && places.any(mark::touches) }

    /**
     * The place for a translation of the text in [box]. It starts from the middle [part] of the height and takes the
     * free room next to it first. Upright text gets wider that way, which suits languages that are read sideways.
     *
     * @param others places of the other texts in this area, which keep the room that is closer to them.
     */
    fun room(box: Box, part: Float, others: List<Box> = emptyList()): Box {
        // The edges of the letters are a bit outside of the box
        val textLeft = (box.left - left) / cell - 2
        val textRight = (box.right - left) / cell + 2
        val textTop = (box.top - top) / cell - 2
        val textBottom = (box.bottom - top) / cell + 2
        fun isOurs(x: Int, y: Int): Boolean {
            if (others.isEmpty()) return true
            val distance = box.distanceTo(left + x * cell, top + y * cell)
            return others.all { it.distanceTo(left + x * cell, top + y * cell) > distance }
        }
        fun isFree(x: Int, y: Int) = isOurs(x, y) &&
            (
                isFilled(x, y) ||
                    (x in textLeft..textRight && y in textTop..textBottom && x in 0 until columns && y in 0 until rows)
                )

        var x1 = ((box.left - left) / cell).coerceIn(0, columns - 1)
        var x2 = ((box.right - 1 - left) / cell).coerceIn(x1, columns - 1)
        val middle = ((box.top + box.bottom) / 2 - top) / cell
        val half = (box.height * part / 2 / cell).toInt()
        var y1 = (middle - half).coerceIn(0, rows - 1)
        var y2 = (middle + half).coerceIn(y1, rows - 1)

        var grows = true
        while (grows) {
            val canLeft = (y1..y2).all { isFree(x1 - 1, it) }
            val canRight = (y1..y2).all { isFree(x2 + 1, it) }
            if (canLeft) x1--
            if (canRight) x2++
            grows = canLeft || canRight
        }
        // No room was found past the letters, so what is there is the outline
        if (x1 >= textLeft) x1 = maxOf(x1, (box.left - left) / cell)
        if (x2 <= textRight) x2 = minOf(x2, (box.right - 1 - left) / cell).coerceAtLeast(x1)
        grows = true
        while (grows) {
            val canUp = (x1..x2).all { isFree(it, y1 - 1) }
            val canDown = (x1..x2).all { isFree(it, y2 + 1) }
            if (canUp) y1--
            if (canDown) y2++
            grows = canUp || canDown
        }
        if (y1 >= textTop) y1 = maxOf(y1, minOf((box.top - top) / cell, y2))
        if (y2 <= textBottom) y2 = minOf(y2, (box.bottom - 1 - top) / cell).coerceAtLeast(y1)
        return Box(left + x1 * cell, top + y1 * cell, left + (x2 + 1) * cell, top + (y2 + 1) * cell)
    }

    internal companion object {
        private const val RING_PART = 0.3f

        /** The cells right around [box]. */
        fun ring(box: Box, lineHeight: Int, left: Int, top: Int, cell: Int): List<Pair<Int, Int>> {
            val gap = (lineHeight / 5).coerceAtLeast(cell)
            val x1 = Math.floorDiv(box.left - gap - left, cell)
            val x2 = Math.floorDiv(box.right + gap - left, cell)
            val y1 = Math.floorDiv(box.top - gap - top, cell)
            val y2 = Math.floorDiv(box.bottom + gap - top, cell)
            return (x1..x2).flatMap { listOf(it to y1, it to y2) } +
                (y1 + 1 until y2).flatMap { listOf(x1 to it, x2 to it) }
        }
    }
}

/**
 * Finds the speech bubbles of a page by filling the colour around a text until the outline stops it.
 *
 * @param pixels gives the colours in a box, row by row.
 */
class BubbleFinder(private val width: Int, private val height: Int, private val pixels: (Box) -> IntArray) {

    private val areas = mutableListOf<Bubble>()

    /** The bubble around [region], or null when it stands on the page itself or on a drawing. */
    fun find(region: TextRegion): Bubble? {
        val area = areas.firstOrNull { it.contains(region) } ?: fill(region)?.also { areas += it }
        return area?.takeUnless { it.isOpen }
    }

    private fun fill(region: TextRegion): Bubble? {
        val reach = (region.lineHeight * REACH).coerceIn(MIN_REACH, MAX_REACH)
        val window = Box(
            (region.left - reach).coerceAtLeast(0),
            (region.top - reach).coerceAtLeast(0),
            (region.right + reach).coerceAtMost(width),
            (region.bottom + reach).coerceAtMost(height),
        )
        val cell = (region.lineHeight / 10).coerceIn(1, 4)
        val columns = window.width / cell
        val rows = window.height / cell
        if (columns < 3 || rows < 3) return null
        val colors = pixels(window)
        val ring = Bubble.ring(region.box, region.lineHeight, window.left, window.top, cell)
            .filter { (x, y) -> x in 0 until columns && y in 0 until rows }
        if (ring.isEmpty()) return null
        val color = mostCommon(ring.map { (x, y) -> colors[y * cell * window.width + x * cell] })

        // 0 is not looked at yet, 1 is another colour, 2 and up are the areas
        val marks = IntArray(columns * rows)
        fun isColor(x: Int, y: Int): Boolean {
            for (py in y * cell until (y + 1) * cell) {
                for (px in x * cell until (x + 1) * cell) {
                    if (!isSame(colors[py * window.width + px], color)) return false
                }
            }
            return true
        }

        val queue = IntArray(columns * rows)
        var next = 2
        var best = 0
        var bestCount = 0
        var isBestOpen = false
        ring.forEach { (seedX, seedY) ->
            if (marks[seedY * columns + seedX] != 0) return@forEach
            var start = 0
            var end = 0
            var isOpen = false
            fun visit(x: Int, y: Int) {
                if (x !in 0 until columns || y !in 0 until rows) {
                    // The edge of the page ends a bubble, the edge of the window does not
                    val isPageEdge = (x < 0 && window.left == 0) || (y < 0 && window.top == 0) ||
                        (x >= columns && window.right == width) || (y >= rows && window.bottom == height)
                    if (!isPageEdge) isOpen = true
                    return
                }
                val index = y * columns + x
                if (marks[index] != 0) return
                if (isColor(x, y)) {
                    marks[index] = next
                    queue[end++] = index
                } else {
                    marks[index] = 1
                }
            }
            visit(seedX, seedY)
            while (start < end) {
                val index = queue[start++]
                val x = index % columns
                val y = index / columns
                visit(x - 1, y)
                visit(x + 1, y)
                visit(x, y - 1)
                visit(x, y + 1)
            }
            if (end == 0) return@forEach
            val count = ring.count { (x, y) -> marks[y * columns + x] == next }
            if (count > bestCount) {
                best = next
                bestCount = count
                // The colour of a whole page is not a bubble either. Strips can be cut into low pictures.
                isBestOpen =
                    isOpen ||
                    end.toLong() * cell * cell > width.toLong() * height.coerceIn(width, width * 2) * PAGE_PART
            }
            next++
        }
        if (best == 0) return null
        val filled = BooleanArray(marks.size) { marks[it] == best }
        return Bubble(window.left, window.top, cell, columns, rows, filled, isBestOpen, color)
    }

    companion object {
        private const val REACH = 16
        private const val MIN_REACH = 160
        private const val MAX_REACH = 640
        private const val PAGE_PART = 0.3f

        /** The compression of pictures changes colours this much. */
        private const val SAME = 40

        private fun red(color: Int) = color shr 16 and 0xFF
        private fun green(color: Int) = color shr 8 and 0xFF
        private fun blue(color: Int) = color and 0xFF

        private fun isSame(one: Int, other: Int) = abs(red(one) - red(other)) <= SAME &&
            abs(green(one) - green(other)) <= SAME &&
            abs(blue(one) - blue(other)) <= SAME

        fun mostCommon(colors: List<Int>): Int {
            val common = colors
                .groupBy { Triple(red(it) / 32, green(it) / 32, blue(it) / 32) }
                .values.maxBy { it.size }
            return common[common.size / 2] or 0xFF000000.toInt()
        }
    }
}
