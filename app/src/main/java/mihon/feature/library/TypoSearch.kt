package mihon.feature.library

import mihon.domain.library.model.search.AndNode
import mihon.domain.library.model.search.GeneralQueryNode
import mihon.domain.library.model.search.QueryNode
import java.text.Normalizer

/** Null for a query with fields, excluded words, or other rules: such a query is meant literally. */
internal fun QueryNode.toTypoSearch(): TypoSearch? {
    val nodes = if (this is AndNode) children else listOf(this)
    val words = nodes.flatMap { node ->
        if (node !is GeneralQueryNode || node.negated) return null
        node.value.toWords()
    }
    return if (words.isEmpty()) null else TypoSearch(words)
}

/** Finds titles although the words were typed with small mistakes. For when the usual search finds nothing. */
internal class TypoSearch(private val words: List<String>) {
    private val query = words.joinToString("")

    fun matches(title: String): Boolean {
        val titleWords = title.toWords()
        if (isClose(query, titleWords.joinToString(""), isUnfinished = false)) return true
        // "onepiece" is also found in "One Piece"
        val pairs = titleWords.zipWithNext { first, second -> first + second }
        return words.withIndex().all { (index, word) ->
            val isLast = index == words.lastIndex
            titleWords.any { isClose(word, it, isUnfinished = isLast) } ||
                pairs.any { isClose(word, it, isUnfinished = false) || (isLast && it.startsWith(word)) }
        }
    }

    /** @param isUnfinished whether [word] may be only the start of the other one, as it may still be typed. */
    private fun isClose(word: String, other: String, isUnfinished: Boolean): Boolean {
        val allowed = when {
            word.length < 4 -> 0
            word.length < 8 -> 1
            else -> 2
        }
        if (word.length - other.length > allowed) return false
        if (!isUnfinished && other.length - word.length > allowed) return false
        val mistakes = countMistakes(word, other)
        return (if (isUnfinished) mistakes.min() else mistakes.last()) <= allowed
    }

    /**
     * How many letters of [word] are wrong, missing, too many, or swapped with their neighbour, compared with the
     * first 0, 1, 2 and so on letters of [other].
     */
    private fun countMistakes(word: String, other: String): IntArray {
        var beforeLast = IntArray(0)
        var last = IntArray(other.length + 1) { it }
        for (i in 1..word.length) {
            val row = IntArray(other.length + 1)
            row[0] = i
            for (j in 1..other.length) {
                val change = if (word[i - 1] == other[j - 1]) 0 else 1
                row[j] = minOf(last[j] + 1, row[j - 1] + 1, last[j - 1] + change)
                if (i > 1 && j > 1 && word[i - 1] == other[j - 2] && word[i - 2] == other[j - 1]) {
                    row[j] = minOf(row[j], beforeLast[j - 2] + 1)
                }
            }
            beforeLast = last
            last = row
        }
        return last
    }
}

private val Accents = Regex("\\p{Mn}+")
private val Separators = Regex("[^\\p{L}\\p{N}]+")

private fun String.toWords(): List<String> {
    return Normalizer.normalize(lowercase(), Normalizer.Form.NFD)
        .replace(Accents, "")
        .split(Separators)
        .filter { it.isNotEmpty() }
}
