package eu.kanade.presentation.more

import androidx.compose.runtime.Immutable

/** What changed in one version of the app. */
@Immutable
internal data class ReleaseNotes(val version: String, val sections: List<Section>) {

    /** A list with the heading above it, such as "✨ NEW". Versions before 1.5.0 have one list without a heading. */
    @Immutable
    data class Section(val title: String?, val points: List<String>)

    companion object {
        /** Reads the changelog of the project: a "## 1.2.3" heading for each version, with lists below it. */
        fun parse(changelog: String): List<ReleaseNotes> {
            return changelog.split(VERSION).drop(1).mapNotNull { text ->
                val sections = sections(text.substringAfter('\n', ""))
                if (sections.isEmpty()) null else ReleaseNotes(text.substringBefore('\n').trim(), sections)
            }
        }

        /** The lists of [text] with their headings. Everything else, such as a download link, is left out. */
        fun sections(text: String): List<Section> {
            val sections = mutableListOf<Section>()
            var title: String? = null
            var lines = mutableListOf<String>()
            text.lineSequence().forEach { line ->
                val heading = HEADING.find(line)
                if (heading != null) {
                    sections += Section(title, points(lines))
                    title = plain(line.substring(heading.range.last + 1))
                    lines = mutableListOf()
                } else {
                    lines += line
                }
            }
            sections += Section(title, points(lines))
            return sections.filter { it.points.isNotEmpty() }
        }

        /** The list items as plain text. A line below an item that is indented belongs to it. */
        private fun points(lines: List<String>): List<String> {
            val points = mutableListOf<String>()
            var isInList = false
            lines.forEach { line ->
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

        private val VERSION = Regex("""^##\s+(?=\d)""", RegexOption.MULTILINE)
        private val HEADING = Regex("""^#{1,6}\s+""")
        private val ITEM = Regex("""^\s*[-*+]\s+""")
        private val LINK = Regex("""\[([^\]]*)]\([^)]*\)""")
        private val MARKS = Regex("""\*\*|`""")
    }
}
