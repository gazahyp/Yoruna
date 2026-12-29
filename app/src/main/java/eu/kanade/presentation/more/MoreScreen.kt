package eu.kanade.presentation.more

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.ReadingGoal
import eu.kanade.presentation.more.settings.widget.SwitchPreferenceWidget
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.updater.AppUpdateDownloader
import eu.kanade.tachiyomi.ui.more.DownloadQueueState
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.Help
import mihon.icons.materialsymbols.automirroredrounded.Label
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.CloudOff
import mihon.icons.materialsymbols.rounded.Download
import mihon.icons.materialsymbols.rounded.Eyeglasses2
import mihon.icons.materialsymbols.rounded.Group
import mihon.icons.materialsymbols.rounded.Info
import mihon.icons.materialsymbols.rounded.MusicNote
import mihon.icons.materialsymbols.rounded.QueryStats
import mihon.icons.materialsymbols.rounded.Settings
import mihon.icons.materialsymbols.rounded.Storage
import mihon.icons.materialsymbols.roundedfilled.Bookmark
import tachiyomi.core.common.Constants
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.glass.GlassIconChip
import tachiyomi.presentation.core.components.glass.LocalGlassTheme
import tachiyomi.presentation.core.components.glass.bouncyPress
import tachiyomi.presentation.core.components.glass.glassCard
import tachiyomi.presentation.core.components.glass.glassCardColor
import tachiyomi.presentation.core.components.glass.glassEdge
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun MoreScreen(
    downloadQueueStateProvider: () -> DownloadQueueState,
    downloadedOnly: Boolean,
    onDownloadedOnlyChange: (Boolean) -> Unit,
    incognitoMode: Boolean,
    onIncognitoModeChange: (Boolean) -> Unit,
    appUpdateVersion: String?,
    appUpdateDownload: AppUpdateDownloader.State,
    onClickAppUpdate: () -> Unit,
    readingProgress: ReadingGoal.Progress,
    onReadingGoalChange: (Int) -> Unit,
    musicBubble: Boolean,
    onMusicBubbleChange: (Boolean) -> Unit,
    musicAdBlock: Boolean,
    onMusicAdBlockChange: (Boolean) -> Unit,
    onClickSocial: () -> Unit,
    onClickMusic: () -> Unit,
    onClickBookmarks: () -> Unit,
    onClickDownloadQueue: () -> Unit,
    onClickCategories: () -> Unit,
    onClickStats: () -> Unit,
    onClickDataAndStorage: () -> Unit,
    onClickSettings: () -> Unit,
    onClickAbout: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current

    Scaffold { contentPadding ->
        ScrollbarLazyColumn(contentPadding = contentPadding) {
            item { YorunaHeader() }
            if (appUpdateVersion != null) {
                item {
                    MenuGroup {
                        AppUpdateItem(
                            version = appUpdateVersion,
                            download = appUpdateDownload,
                            onClick = onClickAppUpdate,
                        )
                    }
                }
            }
            item {
                TileGrid(
                    tiles = listOf(
                        Tile(
                            title = stringResource(MR.strings.label_bookmarks),
                            icon = MaterialSymbols.RoundedFilled.Bookmark,
                            onClick = onClickBookmarks,
                        ),
                        Tile(
                            title = stringResource(MR.strings.label_download_queue),
                            subtitle = downloadQueueText(downloadQueueStateProvider()),
                            icon = MaterialSymbols.Rounded.Download,
                            onClick = onClickDownloadQueue,
                        ),
                        Tile(
                            title = stringResource(MR.strings.categories),
                            icon = MaterialSymbols.AutoMirroredRounded.Label,
                            onClick = onClickCategories,
                        ),
                        Tile(
                            title = stringResource(MR.strings.label_stats),
                            icon = MaterialSymbols.Rounded.QueryStats,
                            onClick = onClickStats,
                        ),
                        Tile(
                            title = stringResource(MR.strings.label_data_storage),
                            icon = MaterialSymbols.Rounded.Storage,
                            onClick = onClickDataAndStorage,
                        ),
                        Tile(
                            title = stringResource(MR.strings.label_settings),
                            icon = MaterialSymbols.Rounded.Settings,
                            onClick = onClickSettings,
                        ),
                    ),
                )
            }
            item {
                MenuGroup {
                    TextPreferenceWidget(
                        title = stringResource(MR.strings.social_title),
                        subtitle = stringResource(MR.strings.social_summary),
                        icon = MaterialSymbols.Rounded.Group,
                        onPreferenceClick = onClickSocial,
                    )
                }
            }
            item { ReadingGoalCard(readingProgress, onReadingGoalChange) }
            item {
                MenuGroup {
                    TextPreferenceWidget(
                        title = stringResource(MR.strings.label_music),
                        subtitle = stringResource(MR.strings.music_summary),
                        icon = MaterialSymbols.Rounded.MusicNote,
                        onPreferenceClick = onClickMusic,
                    )
                    SwitchPreferenceWidget(
                        title = stringResource(MR.strings.pref_music_bubble),
                        subtitle = stringResource(MR.strings.pref_music_bubble_summary),
                        checked = musicBubble,
                        onCheckedChanged = onMusicBubbleChange,
                    )
                    SwitchPreferenceWidget(
                        title = stringResource(MR.strings.pref_music_ad_block),
                        subtitle = stringResource(MR.strings.pref_music_ad_block_summary),
                        checked = musicAdBlock,
                        onCheckedChanged = onMusicAdBlockChange,
                    )
                }
            }
            item {
                MenuGroup {
                    SwitchPreferenceWidget(
                        title = stringResource(MR.strings.label_downloaded_only),
                        subtitle = stringResource(MR.strings.downloaded_only_summary),
                        icon = MaterialSymbols.Rounded.CloudOff,
                        checked = downloadedOnly,
                        onCheckedChanged = onDownloadedOnlyChange,
                    )
                    SwitchPreferenceWidget(
                        title = stringResource(MR.strings.pref_incognito_mode),
                        subtitle = stringResource(MR.strings.pref_incognito_mode_summary),
                        icon = MaterialSymbols.Rounded.Eyeglasses2,
                        checked = incognitoMode,
                        onCheckedChanged = onIncognitoModeChange,
                    )
                }
            }
            item {
                MenuGroup {
                    TextPreferenceWidget(
                        title = stringResource(MR.strings.pref_category_about),
                        icon = MaterialSymbols.Rounded.Info,
                        onPreferenceClick = onClickAbout,
                    )
                    TextPreferenceWidget(
                        title = stringResource(MR.strings.label_help),
                        icon = MaterialSymbols.AutoMirroredRounded.Help,
                        onPreferenceClick = { uriHandler.openUri(Constants.URL_HELP) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AppUpdateItem(version: String, download: AppUpdateDownloader.State, onClick: () -> Unit) {
    val stage = if (download.version == version) download.stage else AppUpdateDownloader.Stage.Available
    TextPreferenceWidget(
        title = when (stage) {
            AppUpdateDownloader.Stage.Downloading -> stringResource(MR.strings.app_update_downloading, version)
            AppUpdateDownloader.Stage.Downloaded -> stringResource(MR.strings.app_update_downloaded, version)
            else -> stringResource(MR.strings.app_update_ready, version)
        },
        subtitle = when (stage) {
            AppUpdateDownloader.Stage.Downloading ->
                stringResource(MR.strings.downloading_with_progress, download.percent)
            AppUpdateDownloader.Stage.Downloaded -> stringResource(MR.strings.app_update_downloaded_summary)
            AppUpdateDownloader.Stage.Failed -> stringResource(MR.strings.app_update_failed)
            AppUpdateDownloader.Stage.Available -> stringResource(MR.strings.app_update_ready_summary)
        },
        icon = if (stage == AppUpdateDownloader.Stage.Downloaded) {
            MaterialSymbols.Rounded.Check
        } else {
            MaterialSymbols.Rounded.Download
        },
        onPreferenceClick = onClick,
    )
}

@Composable
private fun YorunaHeader() {
    Row(
        modifier = Modifier.padding(start = 24.dp, top = 28.dp, end = 24.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .glassCard(RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_yoruna),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp),
            )
        }
        Column(modifier = Modifier.padding(start = 18.dp)) {
            Text(
                text = stringResource(MR.strings.app_name),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = stringResource(MR.strings.yoruna_tagline),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(MR.strings.app_author),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

private class Tile(
    val title: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val subtitle: String? = null,
)

@Composable
private fun TileGrid(tiles: List<Tile>) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { TileCard(tile = it, modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun TileCard(tile: Tile, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .bouncyPress(interactionSource)
            .glassCard(RoundedCornerShape(26.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = tile.onClick,
            )
            .height(112.dp)
            .padding(16.dp),
    ) {
        GlassIconChip {
            Icon(
                imageVector = tile.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = tile.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (tile.subtitle != null) {
            Text(
                text = tile.subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun downloadQueueText(state: DownloadQueueState): String? {
    return when (state) {
        DownloadQueueState.Stopped -> null
        is DownloadQueueState.Paused -> {
            val paused = stringResource(MR.strings.paused)
            if (state.pending == 0) {
                paused
            } else {
                "$paused \u2022 " +
                    pluralStringResource(MR.plurals.download_queue_summary, count = state.pending, state.pending)
            }
        }
        is DownloadQueueState.Downloading -> {
            pluralStringResource(MR.plurals.download_queue_summary, count = state.pending, state.pending)
        }
    }
}

/** One glass card with related rows. Other themes keep a plain list with a line after each group. */
@Composable
internal fun MenuGroup(content: @Composable ColumnScope.() -> Unit) {
    if (!LocalGlassTheme.current) {
        Column(content = content)
        HorizontalDivider()
        return
    }
    val shape = MaterialTheme.shapes.extraLarge
    Column(
        modifier = Modifier
            .padding(horizontal = MaterialTheme.padding.medium, vertical = MaterialTheme.padding.small)
            .clip(shape)
            .background(glassCardColor())
            .glassEdge(shape)
            .padding(vertical = MaterialTheme.padding.small),
        content = content,
    )
}
