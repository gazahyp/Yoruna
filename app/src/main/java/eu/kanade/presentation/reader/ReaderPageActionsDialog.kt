package eu.kanade.presentation.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.tachiyomi.ui.reader.translate.BubbleText
import eu.kanade.tachiyomi.util.system.copyToClipboard
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.BookmarkAdd
import mihon.icons.materialsymbols.rounded.BookmarkRemove
import mihon.icons.materialsymbols.rounded.ContentCopy
import mihon.icons.materialsymbols.rounded.Crop
import mihon.icons.materialsymbols.rounded.Favorite
import mihon.icons.materialsymbols.rounded.Photo
import mihon.icons.materialsymbols.rounded.Save
import mihon.icons.materialsymbols.rounded.Share
import mihon.icons.materialsymbols.roundedfilled.VisibilityOff
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ActionButton
import tachiyomi.presentation.core.components.material.AlertDialog
import tachiyomi.presentation.core.components.material.FilterChip
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun ReaderPageActionsDialog(
    text: BubbleText?,
    isTranslated: Boolean,
    bookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onDismissRequest: () -> Unit,
    onSetAsCover: () -> Unit,
    onShare: (copyToClipboard: Boolean, isTranslated: Boolean) -> Unit,
    onSave: (isTranslated: Boolean) -> Unit,
    onPanel: (isTranslated: Boolean) -> Unit,
    onLike: (isTranslated: Boolean) -> Unit,
    onHide: (() -> Unit)?,
) {
    var showSetCoverDialog by remember { mutableStateOf(false) }
    var withTranslation by remember { mutableStateOf(isTranslated) }

    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            if (text != null) BubbleTexts(text)
            if (isTranslated) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                ) {
                    FilterChip(
                        selected = withTranslation,
                        onClick = { withTranslation = true },
                        label = { Text(stringResource(MR.strings.page_translated)) },
                    )
                    FilterChip(
                        selected = !withTranslation,
                        onClick = { withTranslation = false },
                        label = { Text(stringResource(MR.strings.page_original)) },
                    )
                }
            }
            TextPreferenceWidget(
                title = stringResource(MR.strings.share_panel),
                subtitle = stringResource(MR.strings.share_panel_summary),
                icon = MaterialSymbols.Rounded.Crop,
                onPreferenceClick = { onPanel(withTranslation) },
            )
            TextPreferenceWidget(
                title = stringResource(MR.strings.gallery_add),
                subtitle = stringResource(MR.strings.gallery_add_summary),
                icon = MaterialSymbols.Rounded.Favorite,
                onPreferenceClick = {
                    onLike(withTranslation)
                    onDismissRequest()
                },
            )
            if (onHide != null) {
                TextPreferenceWidget(
                    title = stringResource(MR.strings.promo_page_hide),
                    subtitle = stringResource(MR.strings.promo_page_hide_summary),
                    icon = MaterialSymbols.RoundedFilled.VisibilityOff,
                    onPreferenceClick = {
                        onHide()
                        onDismissRequest()
                    },
                )
            }
            Row(
                modifier = Modifier.padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
            ) {
                ActionButton(
                    modifier = Modifier.weight(1f),
                    title = stringResource(
                        if (bookmarked) MR.strings.action_remove_page_bookmark else MR.strings.action_bookmark_page,
                    ),
                    icon = with(MaterialSymbols.Rounded) { if (bookmarked) BookmarkRemove else BookmarkAdd },
                    onClick = {
                        onToggleBookmark()
                        onDismissRequest()
                    },
                )
                ActionButton(
                    modifier = Modifier.weight(1f),
                    title = stringResource(MR.strings.set_as_cover),
                    icon = MaterialSymbols.Rounded.Photo,
                    onClick = { showSetCoverDialog = true },
                )
                ActionButton(
                    modifier = Modifier.weight(1f),
                    title = stringResource(MR.strings.action_copy_to_clipboard),
                    icon = MaterialSymbols.Rounded.ContentCopy,
                    onClick = {
                        onShare(true, withTranslation)
                        onDismissRequest()
                    },
                )
                ActionButton(
                    modifier = Modifier.weight(1f),
                    title = stringResource(MR.strings.action_share),
                    icon = MaterialSymbols.Rounded.Share,
                    onClick = {
                        onShare(false, withTranslation)
                        onDismissRequest()
                    },
                )
                ActionButton(
                    modifier = Modifier.weight(1f),
                    title = stringResource(MR.strings.action_save),
                    icon = MaterialSymbols.Rounded.Save,
                    onClick = {
                        onSave(withTranslation)
                        onDismissRequest()
                    },
                )
            }
        }
    }

    if (showSetCoverDialog) {
        SetCoverDialog(
            onConfirm = {
                onSetAsCover()
                showSetCoverDialog = false
            },
            onDismiss = { showSetCoverDialog = false },
        )
    }
}

/** What a bubble said before it was translated. */
@Composable
private fun BubbleTexts(text: BubbleText) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectionContainer(modifier = Modifier.weight(1f)) {
            Column {
                Text(
                    text = stringResource(MR.strings.page_original_text),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(text = text.original.replace('\n', ' '), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = text.translation.replace('\n', ' '),
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = { context.copyToClipboard(text.original, text.original) }) {
            Icon(MaterialSymbols.Rounded.ContentCopy, stringResource(MR.strings.action_copy_to_clipboard))
        }
    }
}

@Composable
private fun SetCoverDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        text = {
            Text(stringResource(MR.strings.confirm_set_image_as_cover))
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(MR.strings.action_cancel))
            }
        },
        onDismissRequest = onDismiss,
    )
}
