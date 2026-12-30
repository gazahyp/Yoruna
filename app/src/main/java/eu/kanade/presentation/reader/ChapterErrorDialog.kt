package eu.kanade.presentation.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.util.formattedMessage
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.AlertDialog
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

/**
 * Says why a chapter didn't open, and what can be done about it.
 *
 * @param onFindElsewhere looks for the chapter in other sources, or null if it can't come from there.
 */
@Composable
fun ChapterErrorDialog(
    error: Throwable,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onFindElsewhere: (() -> Unit)?,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(text = stringResource(MR.strings.chapter_failed)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
                Text(
                    text = with(LocalContext.current) { error.formattedMessage },
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
                if (onFindElsewhere != null) Text(text = stringResource(MR.strings.find_elsewhere_hint))
            }
        },
        confirmButton = {
            TextButton(onClick = onFindElsewhere ?: onRetry) {
                Text(
                    text = stringResource(
                        if (onFindElsewhere != null) MR.strings.find_elsewhere else MR.strings.action_retry,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onClose) {
                Text(text = stringResource(MR.strings.action_close))
            }
            if (onFindElsewhere != null) {
                TextButton(onClick = onRetry) {
                    Text(text = stringResource(MR.strings.action_retry))
                }
            }
        },
    )
}

/** Shows that a chapter is being looked for in other [sources]. */
@Composable
fun FindingElsewhereDialog(
    sources: Int,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnClickOutside = false),
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp))
                Text(text = pluralStringResource(MR.plurals.finding_elsewhere, sources, sources))
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
    )
}
