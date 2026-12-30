package eu.kanade.presentation.reader.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.components.RadioMenuItem
import eu.kanade.tachiyomi.ui.reader.setting.GenreModes
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Add
import mihon.icons.materialsymbols.rounded.Delete
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.AlertDialog
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/** The reading mode that comics of a genre open in. */
@Composable
internal fun GenreModesDialog(preferences: ReaderPreferences, onDismissRequest: () -> Unit) {
    val modes by preferences.genreModes.collectAsState()
    var newGenre by rememberSaveable { mutableStateOf("") }
    // The genre whose modes are shown to choose from
    var openGenre by rememberSaveable { mutableStateOf<String?>(null) }

    fun add() {
        val changed = GenreModes.add(modes, newGenre)
        preferences.genreModes.set(changed)
        openGenre = GenreModes.find(changed, listOf(newGenre), sourceName = null)
        newGenre = ""
    }

    val listState = rememberLazyListState()
    LaunchedEffect(openGenre, modes) {
        val index = modes.keys.indexOf(openGenre)
        if (index >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.key == openGenre }) {
            listState.scrollToItem(index)
        }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(MR.strings.genre_modes)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
                Text(stringResource(MR.strings.genre_modes_info))
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false).heightIn(max = 280.dp),
                    state = listState,
                ) {
                    items(modes.entries.toList(), key = { it.key }) { (genre, mode) ->
                        GenreModeItem(
                            genre = genre,
                            mode = ReadingMode.fromPreference(mode),
                            isOpen = openGenre == genre,
                            onOpenChange = { openGenre = genre.takeIf { _ -> it } },
                            onSelect = { preferences.genreModes.set(modes + (genre to it.flagValue)) },
                            onDelete = { preferences.genreModes.set(modes - genre) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newGenre,
                        onValueChange = { newGenre = it },
                        label = { Text(stringResource(MR.strings.genre_modes_genre)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { if (newGenre.isNotBlank()) add() }),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = ::add, enabled = newGenre.isNotBlank()) {
                        Icon(MaterialSymbols.Rounded.Add, stringResource(MR.strings.action_add))
                    }
                }
            }
        },
        dismissButton = {
            if (modes != GenreModes.DEFAULT) {
                TextButton(onClick = { preferences.genreModes.set(GenreModes.DEFAULT) }) {
                    Text(stringResource(MR.strings.action_reset))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(MR.strings.action_close))
            }
        },
    )
}

@Composable
private fun GenreModeItem(
    genre: String,
    mode: ReadingMode,
    isOpen: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onSelect: (ReadingMode) -> Unit,
    onDelete: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable { onOpenChange(true) }
                    .padding(vertical = 6.dp),
            ) {
                Text(genre, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = stringResource(mode.stringRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(expanded = isOpen, onDismissRequest = { onOpenChange(false) }) {
                ReadingMode.entries.forEach {
                    RadioMenuItem(
                        text = { Text(stringResource(it.stringRes)) },
                        isChecked = it == mode,
                        onClick = {
                            onSelect(it)
                            onOpenChange(false)
                        },
                    )
                }
            }
        }
        IconButton(onClick = onDelete) {
            Icon(MaterialSymbols.Rounded.Delete, stringResource(MR.strings.action_delete))
        }
    }
}
