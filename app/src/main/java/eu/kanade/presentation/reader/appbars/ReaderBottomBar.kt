package eu.kanade.presentation.reader.appbars

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences.OneHandedMode
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.BookmarkAdd
import mihon.icons.materialsymbols.rounded.KeyboardDoubleArrowDown
import mihon.icons.materialsymbols.rounded.Settings
import mihon.icons.materialsymbols.rounded.Translate
import mihon.icons.materialsymbols.roundedfilled.Bookmark
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

private val ButtonSpace = 12.dp

/** Only what is used while reading. Reading mode, rotation and crop are in the settings sheet. */
@Composable
fun ReaderBottomBar(
    oneHandedMode: OneHandedMode,
    onClickSettings: () -> Unit,
    autoScrolling: Boolean,
    onToggleAutoScroll: () -> Unit,
    pageBookmarked: Boolean,
    onTogglePageBookmark: () -> Unit,
    translating: Boolean,
    onToggleTranslation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .pointerInput(Unit) {},
        horizontalArrangement = when (oneHandedMode) {
            OneHandedMode.OFF -> Arrangement.SpaceEvenly
            OneHandedMode.RIGHT -> Arrangement.Absolute.spacedBy(ButtonSpace, AbsoluteAlignment.Right)
            OneHandedMode.LEFT -> Arrangement.Absolute.spacedBy(ButtonSpace, AbsoluteAlignment.Left)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onToggleAutoScroll) {
            Icon(
                imageVector = MaterialSymbols.Rounded.KeyboardDoubleArrowDown,
                contentDescription = stringResource(MR.strings.action_auto_scroll),
                tint = if (autoScrolling) MaterialTheme.colorScheme.primary else LocalContentColor.current,
            )
        }

        IconButton(onClick = onTogglePageBookmark) {
            Icon(
                imageVector = if (pageBookmarked) {
                    MaterialSymbols.RoundedFilled.Bookmark
                } else {
                    MaterialSymbols.Rounded.BookmarkAdd
                },
                contentDescription = stringResource(
                    if (pageBookmarked) MR.strings.action_remove_page_bookmark else MR.strings.action_bookmark_page,
                ),
                tint = if (pageBookmarked) MaterialTheme.colorScheme.primary else LocalContentColor.current,
            )
        }

        IconButton(onClick = onToggleTranslation) {
            Icon(
                imageVector = MaterialSymbols.Rounded.Translate,
                contentDescription = stringResource(MR.strings.action_translate_page),
                tint = if (translating) MaterialTheme.colorScheme.primary else LocalContentColor.current,
            )
        }

        IconButton(onClick = onClickSettings) {
            Icon(
                imageVector = MaterialSymbols.Rounded.Settings,
                contentDescription = stringResource(MR.strings.action_settings),
            )
        }
    }
}
