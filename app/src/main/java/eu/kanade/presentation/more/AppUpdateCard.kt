package eu.kanade.presentation.more

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.util.relativeTimeSpanString
import eu.kanade.tachiyomi.data.updater.AppUpdateChecker
import eu.kanade.tachiyomi.data.updater.AppUpdateChecker.Stage
import eu.kanade.tachiyomi.data.updater.AppUpdateDownloader
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.CloudOff
import mihon.icons.materialsymbols.rounded.Download
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.rounded.UpdateDisabled
import tachiyomi.domain.release.model.Release
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import eu.kanade.tachiyomi.data.updater.AppUpdateDownloader.Stage as DownloadStage

/** Says whether there is a newer version, and downloads and installs it right here. */
@Composable
internal fun AppUpdateCard(
    status: AppUpdateChecker.Status,
    release: Release?,
    download: AppUpdateDownloader.State,
    onCheck: () -> Unit,
    onDownload: (Release) -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: (Release) -> Unit,
    onOpen: (Release) -> Unit,
) {
    MenuGroup {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            // A newer version stays in view while the next check runs, or when that check fails
            if (release != null) {
                NewVersion(
                    release = release,
                    download = if (download.version == release.version) download else AppUpdateDownloader.State(),
                    onDownload = { onDownload(release) },
                    onCancelDownload = onCancelDownload,
                    onInstall = { onInstall(release) },
                    onOpen = { onOpen(release) },
                )
            } else {
                CheckStatus(status, onCheck)
            }
        }
    }
}

@Composable
private fun CheckStatus(status: AppUpdateChecker.Status, onCheck: () -> Unit) {
    val lastCheck = if (status.checkedAt > 0) {
        stringResource(MR.strings.update_checked_at, relativeTimeSpanString(status.checkedAt))
    } else {
        stringResource(MR.strings.update_not_checked_summary)
    }
    StatusRow(
        title = when (status.stage) {
            Stage.Checking -> stringResource(MR.strings.update_checking)
            Stage.Latest, Stage.Available -> stringResource(MR.strings.update_latest)
            Stage.Unsupported -> stringResource(MR.strings.update_check_eol)
            Stage.Failed -> stringResource(MR.strings.update_check_failed)
            Stage.Unknown -> stringResource(MR.strings.update_not_checked)
        },
        subtitle = if (status.stage == Stage.Failed) {
            stringResource(MR.strings.update_check_failed_summary)
        } else {
            lastCheck
        },
        isError = status.stage == Stage.Failed,
    ) {
        when (status.stage) {
            Stage.Checking -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
            Stage.Latest, Stage.Available -> StatusIcon(MaterialSymbols.Rounded.Check)
            Stage.Unsupported -> StatusIcon(MaterialSymbols.Rounded.UpdateDisabled)
            Stage.Failed -> StatusIcon(MaterialSymbols.Rounded.CloudOff, isError = true)
            Stage.Unknown -> StatusIcon(MaterialSymbols.Rounded.Refresh)
        }
    }
    FilledTonalButton(
        onClick = onCheck,
        enabled = status.stage != Stage.Checking,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        Icon(
            imageVector = MaterialSymbols.Rounded.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = when (status.stage) {
                Stage.Failed -> stringResource(MR.strings.action_retry)
                Stage.Unknown -> stringResource(MR.strings.check_for_updates)
                else -> stringResource(MR.strings.update_check_again)
            },
        )
    }
}

@Composable
private fun NewVersion(
    release: Release,
    download: AppUpdateDownloader.State,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpen: () -> Unit,
) {
    val version = release.version.removePrefix("v")
    StatusRow(
        title = if (download.stage == DownloadStage.Downloaded) {
            stringResource(MR.strings.app_update_downloaded, version)
        } else {
            stringResource(MR.strings.app_update_ready, version)
        },
        subtitle = if (download.stage == DownloadStage.Failed) {
            stringResource(MR.strings.app_update_failed)
        } else {
            stringResource(MR.strings.whats_new)
        },
        isError = download.stage == DownloadStage.Failed,
    ) {
        StatusIcon(
            with(MaterialSymbols.Rounded) { if (download.stage == DownloadStage.Downloaded) Check else Download },
        )
    }
    val sections = remember(release.info) { ReleaseNotes.sections(release.info) }
    ReleaseNotesView(version = version, sections = sections, modifier = Modifier.padding(top = 12.dp))
    when (download.stage) {
        DownloadStage.Downloading -> {
            DownloadProgress(download)
            TextButton(onClick = onCancelDownload, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(MR.strings.app_update_cancel))
            }
        }
        else -> Button(
            onClick = if (download.stage == DownloadStage.Downloaded) onInstall else onDownload,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
        ) {
            Text(
                text = when (download.stage) {
                    DownloadStage.Downloaded -> stringResource(MR.strings.action_install)
                    DownloadStage.Failed -> stringResource(MR.strings.action_retry)
                    else -> stringResource(MR.strings.update_check_confirm)
                },
            )
        }
    }
    if (download.stage != DownloadStage.Downloading) {
        TextButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
            Text(text = stringResource(MR.strings.update_see_page))
        }
    }
}

@Composable
private fun StatusRow(title: String, subtitle: String, isError: Boolean, icon: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .background(
                    color = MaterialTheme.colorScheme.run { if (isError) error else primary }.copy(alpha = 0.18f),
                    shape = CircleShape,
                ),
        ) {
            icon()
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.run { if (isError) error else onSurfaceVariant },
            )
        }
    }
}

@Composable
private fun StatusIcon(icon: ImageVector, isError: Boolean = false) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.run { if (isError) error else primary },
        modifier = Modifier.size(26.dp),
    )
}

/** A list with a small dot before each item. */
@Composable
internal fun PointList(points: List<String>, modifier: Modifier = Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        points.forEach {
            Row {
                Box(
                    modifier = Modifier
                        .padding(top = 7.dp, end = 12.dp)
                        .size(6.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                )
                Text(text = it, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
