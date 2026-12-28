package eu.kanade.tachiyomi.ui.reader.translate

/** A piece of text that was found on a page. [lineHeight] is the size of its letters. */
data class TextRegion(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val text: String,
    val lineHeight: Int,
) {
    val width get() = right - left
    val height get() = bottom - top
    val centerY get() = (top + bottom) / 2

    /** Room around the letters that is covered together with them, without touching the text in [others]. */
    fun margin(others: List<TextRegion>): Float {
        val room = others.filter { it != this }.minOfOrNull { distanceTo(it) / 2f } ?: Float.MAX_VALUE
        return (lineHeight * 0.3f).coerceIn(3f, 24f).coerceAtMost(room)
    }

    private fun distanceTo(other: TextRegion): Int =
        maxOf(left - other.right, other.left - right, top - other.bottom, other.top - bottom, 0)

    /** A column of letters from top to bottom, as in Japanese comics. */
    val isVertical get() = height > width * 1.5f && text.count { !it.isWhitespace() } > 1

    private fun isNear(other: TextRegion): Boolean {
        val letters = minOf(lineHeight, other.lineHeight)
        // Lines are further apart than the words next to each other, which can be of another bubble
        val gap = (letters * 0.7f).toInt()
        val lineGap = letters
        val isSameSize = maxOf(lineHeight, other.lineHeight) <= minOf(lineHeight, other.lineHeight) * 1.8f
        return isSameSize &&
            left - gap < other.right && other.left - gap < right &&
            top - lineGap < other.bottom && other.top - lineGap < bottom
    }

    /** Whether one text would hide the other. */
    private fun overlaps(other: TextRegion): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom

    companion object {
        /**
         * Joins the pieces that belong to one speech bubble, so that a sentence is translated as a whole.
         *
         * @param isRightToLeft columns of vertical text are read from the right.
         */
        fun merge(regions: List<TextRegion>, isRightToLeft: Boolean): List<TextRegion> {
            val groups = mutableListOf<List<TextRegion>>()
            regions.forEach { region ->
                val near = groups.filter { group -> group.any { it.isNear(region) } }
                groups.removeAll(near)
                groups += near.flatten() + region
            }
            // Bubbles can reach into each other. Those are joined as a whole, so that their lines don't get mixed up.
            val bubbles = groups.map { join(it, isRightToLeft) }.toMutableList()
            while (true) {
                val first = bubbles.firstOrNull { one -> bubbles.any { it !== one && it.overlaps(one) } } ?: break
                val second = bubbles.first { it !== first && it.overlaps(first) }
                bubbles.removeAll { it === first || it === second }
                bubbles += join(listOf(first, second), isRightToLeft)
            }
            return bubbles.sortedBy { it.top }
        }

        private fun join(parts: List<TextRegion>, isRightToLeft: Boolean): TextRegion {
            val isColumns = isRightToLeft && parts.count { it.isVertical } * 2 >= parts.size
            val sorted = if (isColumns) {
                parts.sortedByDescending { it.right }
            } else {
                parts.sortedWith(compareBy({ it.top }, { it.left }))
            }
            return TextRegion(
                left = parts.minOf { it.left },
                top = parts.minOf { it.top },
                right = parts.maxOf { it.right },
                bottom = parts.maxOf { it.bottom },
                text = sorted.joinToString(if (isColumns) "" else " ") { it.text },
                lineHeight = parts.map { it.lineHeight }.average().toInt(),
            )
        }

        /** Makes one sentence out of the lines in a bubble, with words that were cut at a line end put back together. */
        fun clean(text: String, hasSpaces: Boolean): String {
            return if (hasSpaces) {
                text.replace(CUT_WORD, "$1").replace(SPACES, " ").trim()
            } else {
                text.replace(SPACES, "")
            }
        }

        /** Comics are often written in capitals only, which translators take for names and leave as they are. */
        fun lowerCapitals(text: String): String {
            val letters = text.filter { it.isLetter() }
            if (letters.length < 4 || letters.count { it.isUpperCase() } < letters.length * 0.8) return text
            var isStart = true
            return text.lowercase().map { char ->
                val result = if (isStart && char.isLetter()) char.uppercaseChar() else char
                if (char.isLetter()) isStart = false
                if (char in ".!?") isStart = true
                result
            }.joinToString("").replace(ENGLISH_I, "I")
        }

        private val CUT_WORD = Regex("""(\p{L})-\s*\n\s*""")
        private val SPACES = Regex("""\s+""")
        private val ENGLISH_I = Regex("""\bi\b""")
    }
}
