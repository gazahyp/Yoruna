package eu.kanade.tachiyomi.ui.reader.translate

import java.lang.Character.UnicodeScript

/**
 * A piece of text that was found on a page. [lineHeight] is the size of its letters.
 *
 * @property block number of the piece that the reader of the text put this line in, or -1.
 * @property bubble the speech bubble around it, if there is one.
 * @property lines the lines that were joined to this text.
 * @property confidence how sure the reader of the text is, up to 1.
 */
data class TextRegion(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val text: String,
    val lineHeight: Int,
    val block: Int = -1,
    val bubble: Bubble? = null,
    val lines: List<TextRegion> = emptyList(),
    val confidence: Float = 1f,
) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2
    val centerY get() = (top + bottom) / 2
    val box get() = Box(left, top, right, bottom)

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
        val isSameBubble = bubble != null && bubble === other.bubble
        // The outline between two bubbles counts more than how close their texts are
        if (bubble != null && other.bubble != null && !isSameBubble) return false
        if (block >= 0 && block == other.block && bubble === other.bubble) return true

        val letters = minOf(lineHeight, other.lineHeight)
        // Lines are further apart than the words next to each other, which can be of another bubble
        val gap = (letters * if (isSameBubble) 1.5f else 0.7f).toInt()
        val lineGap = if (isSameBubble) letters * 2 else letters
        val isSameSize = maxOf(lineHeight, other.lineHeight) <= letters * if (isSameBubble) 2.5f else 1.8f
        return isSameSize &&
            left - gap < other.right && other.left - gap < right &&
            top - lineGap < other.bottom && other.top - lineGap < bottom
    }

    fun touches(other: TextRegion) =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom

    /** Whether most of this is inside of [other], which has more text. */
    fun isRepeatedBy(other: TextRegion): Boolean {
        if (other === this || other.text.length < text.length || !touches(other)) return false
        // Of two readings that are just as long only one goes
        if (other.text.length == text.length && !isAfter(other)) return false
        val shared = (minOf(right, other.right) - maxOf(left, other.left)).toLong() *
            (minOf(bottom, other.bottom) - maxOf(top, other.top))
        return shared * 2 > width.toLong() * height
    }

    private fun isAfter(other: TextRegion) =
        compareValuesBy(this, other, { it.top }, { it.left }, { it.bottom }, { it.right }) > 0

    /** Whether [other] is the line before or after this one, or a part of the same line. */
    private fun isStackedWith(other: TextRegion, isColumns: Boolean): Boolean {
        val letters = maxOf(lineHeight, other.lineHeight)
        val sharedWidth = minOf(right, other.right) - maxOf(left, other.left)
        val sharedHeight = minOf(bottom, other.bottom) - maxOf(top, other.top)
        val isBelow = sharedWidth > minOf(width, other.width) * STACKED && sharedHeight > -letters * 1.4f
        val isBeside = sharedHeight > minOf(height, other.height) * STACKED &&
            sharedWidth > -letters * if (isColumns) 1.4f else 0.7f
        return isBelow || isBeside
    }

    /** Whether one text would hide the other. */
    private fun overlaps(other: TextRegion): Boolean =
        (bubble == null || other.bubble == null || bubble === other.bubble) && touches(other)

    /** Whether this is a small note next to [word] that tells how to say it. */
    private fun isReadingOf(word: TextRegion): Boolean {
        if (lineHeight > word.lineHeight * 0.65f) return false
        val gap = word.lineHeight / 2
        return if (word.height > word.width) {
            left >= word.centerX && left - word.right < gap && top >= word.top - gap && bottom <= word.bottom + gap
        } else {
            bottom <= word.centerY && word.top - bottom < gap && left >= word.left - gap && right <= word.right + gap
        }
    }

    companion object {
        /**
         * Joins the pieces that belong to one speech bubble, so that a sentence is translated as a whole.
         *
         * @param isRightToLeft columns of vertical text are read from the right.
         */
        fun merge(regions: List<TextRegion>, isRightToLeft: Boolean): List<TextRegion> {
            val groups = mutableListOf<List<TextRegion>>()
            regions.sortedBy { it.bubble == null }.forEach { region ->
                var near = groups.filter { group -> group.any { it.isNear(region) } }
                // A piece between two bubbles must not join them
                if (near.mapNotNull { group -> group.firstNotNullOfOrNull { it.bubble } }.distinct().size > 1) {
                    near = listOf(near.minBy { group -> group.minOf { it.distanceTo(region) } })
                }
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
            val withText = parts.filter { it.text.isNotEmpty() }
            val isColumns = isRightToLeft && withText.count { it.isVertical } * 2 >= withText.size
            val sorted = if (isColumns) withText.sortedByDescending { it.right } else inRows(withText)
            return TextRegion(
                left = parts.minOf { it.left },
                top = parts.minOf { it.top },
                right = parts.maxOf { it.right },
                bottom = parts.maxOf { it.bottom },
                text = sorted.fold("") { text, part ->
                    when {
                        text.isEmpty() -> part.text
                        isColumns -> text + part.text
                        // A word that was cut at the end of the line is put back together later
                        text.last() == '-' -> text + "\n" + part.text
                        else -> text + " " + part.text
                    }
                },
                lineHeight = parts.map { it.lineHeight }.average().toInt(),
                bubble = parts.firstNotNullOfOrNull { it.bubble },
                lines = parts.flatMap { part -> part.lines.ifEmpty { listOf(part) } },
            )
        }

        /**
         * Bubbles that run into each other are one area with a text in each. Every text gets its own piece, so that it
         * is written in its own place.
         */
        fun split(region: TextRegion, isRightToLeft: Boolean): List<TextRegion> {
            if (region.bubble == null || region.lines.size < 2) return listOf(region)
            val isColumns = isRightToLeft && region.lines.count { it.isVertical } * 2 >= region.lines.size
            val groups = mutableListOf<List<TextRegion>>()
            region.lines.forEach { line ->
                val same = groups.filter { group -> group.any { it.isStackedWith(line, isColumns) } }
                groups.removeAll(same)
                groups += same.flatten() + line
            }
            if (groups.size < 2) return listOf(region)
            val pieces = groups.map { join(it, isRightToLeft) }.toMutableList()
            // Texts that reach into each other are one after all
            while (true) {
                val first = pieces.firstOrNull { one -> pieces.any { it !== one && it.overlaps(one) } } ?: break
                val second = pieces.first { it !== first && it.overlaps(first) }
                pieces.removeAll { it === first || it === second }
                pieces += join(first.lines + second.lines, isRightToLeft)
            }
            return if (isColumns) pieces.sortedByDescending { it.right } else pieces.sortedBy { it.top }
        }

        /** From top to bottom, and from left to right for pieces at the same height, even when one is a bit lower. */
        private fun inRows(parts: List<TextRegion>): List<TextRegion> {
            val rows = mutableListOf<MutableList<TextRegion>>()
            parts.sortedBy { it.top }.forEach { part ->
                val row = rows.lastOrNull()
                val isSameRow = row != null && row.all { other ->
                    val shared = minOf(part.bottom, other.bottom) - maxOf(part.top, other.top)
                    shared > minOf(part.height, other.height) / 2 &&
                        (part.left >= other.right || part.right <= other.left)
                }
                if (isSameRow) row.add(part) else rows += mutableListOf(part)
            }
            return rows.flatMap { row -> row.sortedBy { it.left } }
        }

        /**
         * Empties the small kana that tell how to say the characters next to them. They would be read as extra words in
         * the middle of a sentence.
         */
        fun withoutReadings(lines: List<TextRegion>): List<TextRegion> = lines.map { line ->
            val isKana = line.text.any { it.isLetter() } && line.text.filter { it.isLetter() }.all {
                val script = UnicodeScript.of(it.code)
                script == UnicodeScript.HIRAGANA || script == UnicodeScript.KATAKANA || it == 'ー'
            }
            val word = if (isKana) lines.firstOrNull { it !== line && line.isReadingOf(it) } else null
            if (word == null) {
                line
            } else {
                line.copy(text = "", lineHeight = word.lineHeight, block = word.block, bubble = word.bubble)
            }
        }

        /** Makes one sentence out of the lines in a bubble, with words that were cut at a line end put back together. */
        fun clean(text: String, hasSpaces: Boolean): String {
            return if (hasSpaces) {
                text.replace(CUT_WORD, "$1")
                    .replace("|", "")
                    .replace(WRONG_Y, "Y")
                    .replace(WRONG_O, "O")
                    .replace(GRADE, "$1 $2")
                    .replace(DOTS, "...")
                    .replace(SPACES, " ")
                    .trim()
            } else {
                text.replace(SPACES, "").replace(DOTS, "...")
            }
        }

        /**
         * Comics are often written in capitals only, which translators take for names and leave as they are.
         *
         * @param isEnglish single letters are grades or names there, as in "I GOT A C" and "PLAN B".
         */
        fun lowerCapitals(text: String, isEnglish: Boolean = false): String {
            val letters = text.filter { it.isLetter() }
            if (letters.length < 4 || letters.count { it.isUpperCase() } < letters.length * 0.8) return text
            var isStart = true
            return text.lowercase().map { char ->
                val result = if (isStart && char.isLetter()) char.uppercaseChar() else char
                if (char.isLetter()) isStart = false
                if (char in ".!?") isStart = true
                result
            }.joinToString("").replace(ENGLISH_I, "I")
                .replace(NAME) { match -> match.value.replaceFirstChar { it.uppercase() } }
                .let { if (isEnglish) it.replace(ENGLISH_LETTER) { match -> match.value.uppercase() } else it }
        }

        /** Spanish sentences start with marks that are read as letters, as in "iHOLA!" and "żQUÉ?". */
        fun openMarks(text: String): String = text.replace(OPEN_QUESTION, "¿").replace(OPEN_CALL, "¡")

        /** Whether this is only the website of the translators. */
        fun isAddress(text: String): Boolean = text.length < 50 && ADDRESS.containsMatchIn(text)

        /** Lines in the middle of a bubble are above each other for more than this part. */
        private const val STACKED = 0.5f

        private val CUT_WORD = Regex("""(\p{L})-\s*\n\s*""")

        /** The space before a grade is small, so "RANKED C" is read as "RANKEDC". No word ends like this. */
        private val GRADE = Regex("""\b(RANKED(?=[A-FS]\b)|RANK(?=[A-DF]\b)|CLASS(?=[A-DF]\b))([A-FS])\b""")
        private val SPACES = Regex("""\s+""")

        // Three dots are read as a colon, which stands at the end of a sentence in no Asian comic
        private val DOTS = Regex("""[.:]*(\.:|:\.)[.:]*|(?<=[^\x00-\u024F]):(?=\s*$)""")
        private val ENGLISH_I = Regex("""\bi\b""")

        // Not the stutter in "w-what", and not the "s" of "it's"
        private val ENGLISH_LETTER = Regex(
            """(?<![\p{L}\p{N}'’-])(([b-hj-z])(?!\p{L}|['’](?!s\b)|-\2)|a(?=-(rank|class|grade|level|team)\b))""",
        )
        private val NAME = Regex("""\b\p{L}+(?=-(san|kun|chan|sama|senpai|sensei|ssi)\b)""")

        private val ADDRESS = Regex("""^\W*(\w{1,2}\s+)?\S*\w\.(com|net|org|online|io|xyz|gg|site)\b\S*$""")

        private val OPEN_QUESTION = Regex("""(?<!\p{L}\p{L})[żŻžŽ](?=\p{L})|(?<!\p{L})é(?=\p{Lu}{2})""")
        private val OPEN_CALL = Regex("""(?<!\p{L})[iİıl](?=[¿\p{Lu}])""")

        // Hand lettering makes these look like numbers in the middle of a word, as in "4OU" and "G0T"
        private val WRONG_Y = Regex("""(?<=\p{Lu}{2})4(?!\d)|(?<![\d\p{L}])4(?=OU\b|OUR\b|EAH\b|ES\b|EP\b)""")
        private val WRONG_O = Regex("""(?<=\p{Lu})0(?=\p{Lu})|(?<=\p{Lu}{2})0(?![\d\p{L}])""")
    }
}
