package eu.kanade.presentation.reader.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.translate.Glossary
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Delete
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.AlertDialog
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/** Names and terms that are translated the way the user wants. */
@Composable
fun GlossaryDialog(preferences: ReaderPreferences, onDismissRequest: () -> Unit) {
    val text by preferences.translateGlossary.collectAsState()
    val entries = remember(text) { Glossary.parse(text) }
    var word by rememberSaveable { mutableStateOf("") }
    var translation by rememberSaveable { mutableStateOf("") }

    fun add() {
        if (word.isBlank()) return
        preferences.translateGlossary.set(Glossary.format(Glossary.with(entries, word, translation)))
        word = ""
        translation = ""
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(MR.strings.pref_translate_glossary)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
                Text(stringResource(MR.strings.translate_glossary_info))
                OutlinedTextField(
                    value = word,
                    onValueChange = { word = it },
                    label = { Text(stringResource(MR.strings.translate_glossary_word)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = translation,
                    onValueChange = { translation = it },
                    label = { Text(stringResource(MR.strings.translate_glossary_translation)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = ::add,
                    enabled = word.isNotBlank(),
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(stringResource(MR.strings.action_add))
                }
                LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                    items(entries, key = { it.word.lowercase() }) { entry ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
                                Text(entry.word, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = if (entry.word == entry.translation) {
                                        stringResource(MR.strings.translate_glossary_kept)
                                    } else {
                                        entry.translation
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { preferences.translateGlossary.set(Glossary.format(entries - entry)) },
                            ) {
                                Icon(MaterialSymbols.Rounded.Delete, stringResource(MR.strings.action_delete))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    // Someone may forget to add the last one
                    add()
                    onDismissRequest()
                },
            ) {
                Text(stringResource(MR.strings.action_close))
            }
        },
    )
}
