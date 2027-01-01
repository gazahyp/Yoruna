package eu.kanade.presentation.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.source.website.Website
import okhttp3.HttpUrl
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.AlertDialog
import tachiyomi.presentation.core.i18n.stringResource

/** Adds a site to read from, or changes [website]. */
@Composable
fun WebsiteDialog(
    website: Website?,
    onSave: (name: String, url: HttpUrl) -> Unit,
    onDismiss: () -> Unit,
) {
    var address by rememberSaveable { mutableStateOf(website?.url.orEmpty()) }
    var name by rememberSaveable { mutableStateOf(website?.name.orEmpty()) }
    val url = Website.parseUrl(address)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (website == null) MR.strings.action_add_website else MR.strings.action_edit_website),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(MR.strings.website_info))
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text(stringResource(MR.strings.website_address)) },
                    placeholder = { Text("https://") },
                    isError = address.isNotBlank() && url == null,
                    supportingText = if (address.isNotBlank() && url == null) {
                        { Text(stringResource(MR.strings.website_address_invalid)) }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(MR.strings.website_name)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { url?.let { onSave(name, it) } },
                enabled = url != null,
            ) {
                Text(stringResource(MR.strings.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(MR.strings.action_cancel))
            }
        },
    )
}
