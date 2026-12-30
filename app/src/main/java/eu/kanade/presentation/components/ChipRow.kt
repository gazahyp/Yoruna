package eu.kanade.presentation.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import tachiyomi.presentation.core.components.material.FilterChip

/**
 * A few [RowChip]s that fill the whole row evenly. When their texts are too long for that, such as with a big font,
 * they go on in the next row, so none of them is ever cut off or out of sight.
 */
@Composable
fun ChipRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier.fillMaxWidth()) { measurables, constraints ->
        val gap = 8.dp.roundToPx()
        val natural = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else natural.sum() + gap * natural.size
        val chips = measurables.iterator()
        val rows = chipWidths(natural, width, gap).map { row ->
            row.map { chips.next().measure(Constraints.fixedWidth(it)) }
        }
        layout(width, rows.sumOf { row -> row.maxOf { it.height } }) {
            var y = 0
            rows.forEach { row ->
                var x = 0
                row.forEach {
                    it.placeRelative(x, y)
                    x += it.width + gap
                }
                y += row.maxOf { it.height }
            }
        }
    }
}

/** A chip with its text in the middle, for [ChipRow]. */
@Composable
fun RowChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        modifier = modifier,
        contentPadding = PaddingValues(0.dp),
    )
}

/**
 * The widths of the chips, row by row: as few rows as possible, with about as many chips in each.
 *
 * @param natural how wide the chips are with nothing to spare.
 */
internal fun chipWidths(natural: List<Int>, maxWidth: Int, gap: Int): List<List<Int>> {
    if (natural.isEmpty()) return emptyList()
    val rows = natural.indices.map { natural.chunked((natural.size + it) / (it + 1)) }
        .firstOrNull { rows -> rows.all { it.sum() + gap * (it.size - 1) <= maxWidth } }
        ?: return natural.map { listOf(maxWidth) }
    return rows.map { row ->
        val space = maxWidth - gap * (row.size - 1)
        val share = space / row.size
        if (row.all { it <= share }) row.map { share } else row.map { it + (space - row.sum()) / row.size }
    }
}
