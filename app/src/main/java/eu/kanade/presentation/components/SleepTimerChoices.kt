package eu.kanade.presentation.components

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

/** The clock of the sleep timers, for the minutes that are left. */
@Composable
fun rememberTimerClock(timer: Any?): State<Long> = produceState(SystemClock.elapsedRealtime(), timer) {
    while (true) {
        value = SystemClock.elapsedRealtime()
        delay(1.seconds)
    }
}

/**
 * One row with the choices of a sleep timer. A tap on the one that is set turns it off.
 *
 * @param endText the last choice, which has null instead of minutes.
 */
@Composable
fun SleepTimerChoices(
    label: String,
    minutes: List<Int>,
    endText: String,
    isSelected: (Int?) -> Boolean,
    onSelect: (Int?) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            (minutes + null).forEach { choice ->
                val selected = isSelected(choice)
                Text(
                    text = choice?.toString() ?: endText,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) colors.onPrimary else colors.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(if (choice == null) 1.7f else 1f)
                        .clip(CircleShape)
                        .background(if (selected) colors.primary else colors.surfaceContainerHighest)
                        .selectable(selected = selected, role = Role.RadioButton) {
                            if (selected) onCancel() else onSelect(choice)
                        }
                        .padding(vertical = 7.dp),
                )
            }
        }
    }
}
