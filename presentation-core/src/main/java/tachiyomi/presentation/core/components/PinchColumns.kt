package tachiyomi.presentation.core.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/** Zoom that a pinch needs for one column more or less. */
private const val ZOOM_PER_COLUMN = 1.25f

/**
 * New column count and the zoom that is left over. Spreading the fingers makes the covers bigger, so it takes a
 * column away.
 */
fun pinchColumns(columns: Int, zoom: Float, range: IntRange): Pair<Int, Float> {
    var newColumns = columns
    var rest = zoom
    while (rest >= ZOOM_PER_COLUMN) {
        newColumns--
        rest /= ZOOM_PER_COLUMN
    }
    while (rest <= 1 / ZOOM_PER_COLUMN) {
        newColumns++
        rest *= ZOOM_PER_COLUMN
    }
    return newColumns.coerceIn(range) to rest
}

/** Changes the number of columns with two fingers. One finger still scrolls. */
@Composable
fun Modifier.pinchToChangeColumns(
    columns: () -> Int,
    onChange: (Int) -> Unit,
    range: IntRange = 1..10,
): Modifier {
    val currentColumns by rememberUpdatedState(columns)
    val currentOnChange by rememberUpdatedState(onChange)
    return pointerInput(range) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var zoom = 1f
            var count = 0
            do {
                // The first pass reaches this before the list, so two fingers never scroll it
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.count { it.pressed } >= 2) {
                    if (count == 0) count = currentColumns()
                    zoom *= event.calculateZoom()
                    val (newCount, rest) = pinchColumns(count, zoom, range)
                    zoom = rest
                    if (newCount != count) {
                        count = newCount
                        currentOnChange(newCount)
                    }
                    event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }
}
