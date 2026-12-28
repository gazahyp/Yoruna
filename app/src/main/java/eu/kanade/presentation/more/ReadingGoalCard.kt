package eu.kanade.presentation.more

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.ReadingGoal
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Book
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.LocalFireDepartment
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

/** Today's reading time as a ring around a book, and the days in a row that reached the goal. */
@Composable
internal fun ReadingGoalCard(progress: ReadingGoal.Progress, onGoalChange: (Int) -> Unit) {
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    if (isChoosing) {
        GoalDialog(
            goalMinutes = progress.goalMinutes,
            onSelect = {
                onGoalChange(it)
                isChoosing = false
            },
            onDismiss = { isChoosing = false },
        )
    }
    val part by animateFloatAsState(targetValue = progress.part, label = "readingGoal")
    MenuGroup {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { isChoosing = true }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { part },
                    modifier = Modifier.size(46.dp),
                    strokeWidth = 4.dp,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
                Icon(
                    imageVector = with(MaterialSymbols.Rounded) { if (progress.isReached) Check else Book },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = stringResource(MR.strings.reading_goal),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = if (progress.goalMinutes == 0) {
                        stringResource(MR.strings.reading_goal_unset)
                    } else {
                        stringResource(MR.strings.reading_goal_today, progress.todayMinutes, progress.goalMinutes)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (progress.streak > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.LocalFireDepartment,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = pluralStringResource(MR.plurals.day, progress.streak, progress.streak),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GoalDialog(goalMinutes: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(MR.strings.reading_goal)) },
        text = {
            Column {
                Text(text = stringResource(MR.strings.reading_goal_info))
                FlowRow(
                    modifier = Modifier.padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GOAL_MINUTES.forEach {
                        FilterChip(
                            selected = goalMinutes == it,
                            onClick = { onSelect(it) },
                            label = {
                                Text(
                                    text = if (it == 0) {
                                        stringResource(MR.strings.off)
                                    } else {
                                        stringResource(MR.strings.duration_minutes_short, it)
                                    },
                                )
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(MR.strings.action_close)) }
        },
    )
}

private val GOAL_MINUTES = listOf(0, 10, 15, 20, 30, 45, 60, 90, 120)
