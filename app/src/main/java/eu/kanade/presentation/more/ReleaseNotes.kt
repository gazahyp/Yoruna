package eu.kanade.presentation.more

import androidx.compose.runtime.Immutable

/** What changed in one version of the app. */
@Immutable
internal data class ReleaseNotes(val version: String, val points: List<String>) {

    companion object {
        /** Reads the changelog of the project: a "## 1.2.3" heading for each version, with a list below it. */
        fun parse(changelog: String): List<ReleaseNotes> {
            return changelog.split(HEADING).drop(1).mapNotNull { section ->
                val points = points(section.substringAfter('\n', ""))
                if (points.isEmpty()) null else ReleaseNotes(section.substringBefore('\n').trim(), points)
            }
        }

        /** The list items of [text], as plain text. A line below an item that is indented belongs to it. */
        fun points(text: String): List<String> {
            val points = mutableListOf<String>()
            var isInList = false
            text.lineSequence().forEach { line ->
                val item = ITEM.find(line)
                when {
                    item != null -> points += line.substring(item.range.last + 1)
                    isInList && line.startsWith("  ") -> points += "${points.removeAt(points.lastIndex)} ${line.trim()}"
                }
                isInList = item != null || (isInList && line.startsWith("  "))
            }
            return points.map(::plain).filter { it.isNotEmpty() }
        }

        private fun plain(text: String) = text.replace(LINK, "$1").replace(MARKS, "").trim()

        private val HEADING = Regex("""^##\s+(?=\d)""", RegexOption.MULTILINE)
        private val ITEM = Regex("""^\s*[-*+]\s+""")
        private val LINK = Regex("""\[([^\]]*)]\([^)]*\)""")
        private val MARKS = Regex("""\*\*|`""")
    }
}
