package eu.kanade.presentation.more

import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.manga.components.MarkdownRender
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.tachiyomi.data.updater.AppUpdateDownloader
import eu.kanade.tachiyomi.data.updater.AppUpdateDownloader.Stage
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.OpenInNew
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.UpdateDisabled
import mihon.icons.materialsymbols.rounded.Verified
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.AlertDialog
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.InfoScreen

@Composable
fun NewUpdateScreen(
    versionName: String,
    changelogInfo: String,
    download: AppUpdateDownloader.State,
    onOpenInBrowser: () -> Unit,
    onAcceptUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onRejectUpdate: () -> Unit,
    onSkipUpdate: () -> Unit,
) {
    var showSkipDialog by remember { mutableStateOf(false) }
    if (showSkipDialog) {
        val dismiss = { showSkipDialog = false }
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(text = stringResource(MR.strings.update_check_skip_title, versionName)) },
            text = { Text(text = stringResource(MR.strings.update_check_skip_message)) },
            dismissButton = {
                TextButton(onClick = dismiss) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        dismiss()
                        onSkipUpdate()
                    },
                ) {
                    Text(text = stringResource(MR.strings.action_ok))
                }
            },
        )
    }

    val isDownloading = download.stage == Stage.Downloading
    InfoScreen(
        icon = MaterialSymbols.Rounded.Verified,
        headingText = stringResource(
            if (download.stage == Stage.Downloaded) {
                MR.strings.app_update_downloaded_title
            } else {
                MR.strings.update_check_notification_update_available
            },
        ),
        subtitleText = versionName,
        acceptText = when (download.stage) {
            Stage.Downloaded -> stringResource(MR.strings.action_install)
            Stage.Failed -> stringResource(MR.strings.action_retry)
            else -> stringResource(MR.strings.update_check_confirm)
        },
        onAcceptClick = onAcceptUpdate,
        acceptContent = if (isDownloading) {
            { DownloadProgress(download) }
        } else {
            null
        },
        rejectText = stringResource(if (isDownloading) MR.strings.action_close else MR.strings.action_not_now),
        onRejectClick = onRejectUpdate,
        rejectAction = {
            if (isDownloading) {
                OutlinedButton(onClick = onCancelDownload) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.Close,
                        contentDescription = stringResource(MR.strings.app_update_cancel),
                    )
                }
            } else {
                OutlinedButton(onClick = { showSkipDialog = true }) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.UpdateDisabled,
                        contentDescription = stringResource(MR.strings.update_check_skip),
                    )
                }
            }
        },
    ) {
        if (download.stage == Stage.Failed) {
            Text(
                text = updateFailedText(download),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = MaterialTheme.padding.large),
        ) {
            val sections = remember(changelogInfo) { ReleaseNotes.sections(changelogInfo) }
            if (sections.isNotEmpty()) {
                ReleaseNotesView(version = versionName.removePrefix("v"), sections = sections)
            } else {
                MarkdownRender(
                    content = changelogInfo,
                    flavour = remember { GFMFlavourDescriptor() },
                )
            }

            TextButton(
                onClick = onOpenInBrowser,
                modifier = Modifier.padding(top = MaterialTheme.padding.small),
            ) {
                Text(text = stringResource(MR.strings.update_check_open))
                Spacer(modifier = Modifier.width(MaterialTheme.padding.extraSmall))
                Icon(imageVector = MaterialSymbols.AutoMirroredRounded.OpenInNew, contentDescription = null)
            }
        }
    }
}

@Composable
internal fun updateFailedText(download: AppUpdateDownloader.State): String = stringResource(
    if (download.isStorageFull) MR.strings.app_update_failed_storage else MR.strings.app_update_failed,
)

/** Stands where the download button was, so that it is clear that nothing has to be pressed again. */
@Composable
internal fun DownloadProgress(download: AppUpdateDownloader.State) {
    val context = LocalContext.current
    Column(
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = MaterialTheme.padding.small),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(MR.strings.downloading_with_progress, download.percent),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (download.total > 0) {
                Text(
                    text = stringResource(
                        MR.strings.app_update_progress,
                        Formatter.formatShortFileSize(context, download.downloaded),
                        Formatter.formatShortFileSize(context, download.total),
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        val barModifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
        if (download.total > 0) {
            val progress by animateFloatAsState(targetValue = download.progress, label = "updateProgress")
            LinearProgressIndicator(progress = { progress }, modifier = barModifier)
        } else {
            LinearProgressIndicator(modifier = barModifier)
        }
        Text(
            text = stringResource(MR.strings.app_update_keeps_going),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@PreviewLightDark
@Composable
private fun NewUpdateScreenPreview() {
    TachiyomiPreviewTheme {
        NewUpdateScreen(
            versionName = "v0.99.9",
            changelogInfo = """
                ## Yay
                Foobar

                ### More info
                - Hello
                - World
            """.trimIndent(),
            download = AppUpdateDownloader.State(
                version = "v0.99.9",
                stage = Stage.Downloading,
                downloaded = 16_000_000,
                total = 38_000_000,
            ),
            onOpenInBrowser = {},
            onAcceptUpdate = {},
            onCancelDownload = {},
            onRejectUpdate = {},
            onSkipUpdate = {},
        )
    }
}
