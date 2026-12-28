package eu.kanade.tachiyomi.ui.reader.translate

/**
 * Makes the best of two readings of the same speech bubble. The larger one is right more often, but not always: it
 * finds "RANK" where the first one read "BANK", and at times loses the mark in "YOU'RE" or finds a letter in a drawing.
 */
object SecondReading {

    /** Whether the readings have different letters in a word, so that a third one has to tell which is right. */
    fun isInDoubt(first: String, again: String): Boolean =
        isAlike(first, again) && changes(words(first), words(again)).any { (old, new) -> isOtherWord(old, new) }

    /** @param third one more reading, which decides about words with different letters. */
    fun merge(first: String, again: String, third: String?): String {
        if (first == again || !isAlike(first, again)) return first
        val known = third?.let { words(it).map(::letters) }.orEmpty()
        return changes(words(first), words(again)).flatMap { (old, new) ->
            when {
                old == new -> old
                marks(new) < marks(old) -> old
                isOtherWord(old, new) -> if (new.isNotEmpty() && known.has(new.map(::letters))) new else old
                // The same letters, with a space or a mark that was overlooked
                new.size > old.size || marks(new) > marks(old) -> new
                else -> old
            }
        }.joinToString(" ")
    }

    private fun words(text: String) = text.split(' ').filter { it.isNotEmpty() }

    private fun letters(word: String) = word.filter { it.isLetterOrDigit() }.uppercase()

    private fun marks(words: List<String>) = words.sumOf { word ->
        word.indices.count { word[it] in "'’" && it > 0 && it < word.lastIndex }
    }

    private fun isOtherWord(old: List<String>, new: List<String>) =
        old.joinToString("", transform = ::letters) != new.joinToString("", transform = ::letters)

    private fun List<String>.has(part: List<String>) = windowed(part.size).any { it == part }

    /** Two readings that have little in common are not of the same text. */
    private fun isAlike(first: String, again: String): Boolean {
        val one = letters(first)
        val two = letters(again)
        return one.isNotEmpty() && distance(one, two) <= maxOf(1, one.length / 6)
    }

    private fun distance(one: String, two: String): Int {
        var row = IntArray(two.length + 1) { it }
        one.forEachIndexed { index, char ->
            val next = IntArray(two.length + 1)
            next[0] = index + 1
            two.forEachIndexed { at, other ->
                next[at + 1] = minOf(next[at] + 1, row[at + 1] + 1, row[at] + if (char == other) 0 else 1)
            }
            row = next
        }
        return row.last()
    }

    /** The words of both side by side. Words that are the same in both split the text into parts. */
    private fun changes(first: List<String>, again: List<String>): List<Pair<List<String>, List<String>>> {
        val same = Array(first.size + 1) { IntArray(again.size + 1) }
        for (i in first.indices.reversed()) {
            for (j in again.indices.reversed()) {
                same[i][j] = if (first[i] == again[j]) same[i + 1][j + 1] + 1 else maxOf(same[i + 1][j], same[i][j + 1])
            }
        }
        val parts = mutableListOf<Pair<List<String>, List<String>>>()
        var old = mutableListOf<String>()
        var new = mutableListOf<String>()
        fun close() {
            if (old.isEmpty() && new.isEmpty()) return
            // Next to each other, but each word is a change by itself
            if (old.size == new.size) old.zip(new) { a, b -> parts += listOf(a) to listOf(b) } else parts += old to new
            old = mutableListOf()
            new = mutableListOf()
        }
        var i = 0
        var j = 0
        while (i < first.size || j < again.size) {
            when {
                i < first.size && j < again.size && first[i] == again[j] -> {
                    close()
                    parts += listOf(first[i]) to listOf(again[j])
                    i++
                    j++
                }
                j == again.size || (i < first.size && same[i + 1][j] >= same[i][j + 1]) -> old += first[i++]
                else -> new += again[j++]
            }
        }
        close()
        return parts
    }
}
