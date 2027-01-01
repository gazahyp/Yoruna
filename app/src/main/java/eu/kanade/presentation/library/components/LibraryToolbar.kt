package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.SearchToolbar
import eu.kanade.tachiyomi.data.updater.AppUpdateDownloader
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.Download
import mihon.icons.materialsymbols.rounded.FilterList
import mihon.icons.materialsymbols.rounded.FlipToBack
import mihon.icons.materialsymbols.rounded.SelectAll
import mihon.icons.materialsymbols.roundedfilled.ViewModule
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.Pill
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.active
import java.time.LocalTime

@Composable
fun LibraryToolbar(
    hasActiveFilters: Boolean,
    selectedCount: Int,
    title: LibraryToolbarTitle,
    onClickUnselectAll: () -> Unit,
    onClickSelectAll: () -> Unit,
    onClickInvertSelection: () -> Unit,
    appUpdateVersion: String?,
    appUpdateDownload: AppUpdateDownloader.State,
    onClickAppUpdate: () -> Unit,
    onClickFilter: () -> Unit,
    onClickDisplay: () -> Unit,
    onClickRefresh: () -> Unit,
    onClickGlobalUpdate: () -> Unit,
    onClickDice: () -> Unit,
    onClickPickForMe: () -> Unit,
    onClickOpenRandomManga: () -> Unit,
    searchQuery: String?,
    onSearchQueryChange: (String?) -> Unit,
    scrollBehavior: TopAppBarScrollBehavior?,
) = when {
    selectedCount > 0 -> LibrarySelectionToolbar(
        selectedCount = selectedCount,
        onClickUnselectAll = onClickUnselectAll,
        onClickSelectAll = onClickSelectAll,
        onClickInvertSelection = onClickInvertSelection,
    )
    else -> LibraryRegularToolbar(
        title = title,
        hasFilters = hasActiveFilters,
        searchQuery = searchQuery,
        onSearchQueryChange = onSearchQueryChange,
        appUpdateVersion = appUpdateVersion,
        appUpdateDownload = appUpdateDownload,
        onClickAppUpdate = onClickAppUpdate,
        onClickFilter = onClickFilter,
        onClickDisplay = onClickDisplay,
        onClickRefresh = onClickRefresh,
        onClickGlobalUpdate = onClickGlobalUpdate,
        onClickDice = onClickDice,
        onClickPickForMe = onClickPickForMe,
        onClickOpenRandomManga = onClickOpenRandomManga,
        scrollBehavior = scrollBehavior,
    )
}

@Composable
private fun LibraryRegularToolbar(
    title: LibraryToolbarTitle,
    hasFilters: Boolean,
    searchQuery: String?,
    onSearchQueryChange: (String?) -> Unit,
    appUpdateVersion: String?,
    appUpdateDownload: AppUpdateDownloader.State,
    onClickAppUpdate: () -> Unit,
    onClickFilter: () -> Unit,
    onClickDisplay: () -> Unit,
    onClickRefresh: () -> Unit,
    onClickGlobalUpdate: () -> Unit,
    onClickDice: () -> Unit,
    onClickPickForMe: () -> Unit,
    onClickOpenRandomManga: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior?,
) {
    val pillAlpha = if (isSystemInDarkTheme()) 0.12f else 0.08f
    SearchToolbar(
        titleContent = {
            Column {
                Text(
                    text = stringResource(currentGreeting()),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title.text,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, false),
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    if (title.numberOfManga != null) {
                        Pill(
                            text = "${title.numberOfManga}",
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = pillAlpha),
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        },
        searchQuery = searchQuery,
        onChangeSearchQuery = onSearchQueryChange,
        actions = {
            val filterTint = if (hasFilters) MaterialTheme.colorScheme.active else LocalContentColor.current
            if (appUpdateVersion != null) {
                AppUpdateButton(
                    version = appUpdateVersion,
                    download = appUpdateDownload,
                    onClick = onClickAppUpdate,
                )
            }
            val displayTitle = stringResource(MR.strings.action_customize_display)
            AppBarActions(
                listOf(
                    AppBar.Action(
                        title = stringResource(MR.strings.action_filter),
                        icon = MaterialSymbols.Rounded.FilterList,
                        iconTint = filterTint,
                        onClick = onClickFilter,
                    ),
                    // The update button takes this place, so that the title keeps its room.
                    if (appUpdateVersion == null) {
                        AppBar.Action(
                            title = displayTitle,
                            icon = MaterialSymbols.RoundedFilled.ViewModule,
                            onClick = onClickDisplay,
                        )
                    } else {
                        AppBar.OverflowAction(title = displayTitle, onClick = onClickDisplay)
                    },
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.dice_title),
                        onClick = onClickDice,
                    ),
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.pick_title),
                        onClick = onClickPickForMe,
                    ),
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.action_update_library),
                        onClick = onClickGlobalUpdate,
                    ),
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.action_update_category),
                        onClick = onClickRefresh,
                    ),
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.action_open_random_manga),
                        onClick = onClickOpenRandomManga,
                    ),
                ),
            )
        },
        scrollBehavior = scrollBehavior,
    )
}

/** Only visible while a newer version is waiting. A ring around it shows how far its download is. */
@Composable
private fun AppUpdateButton(version: String, download: AppUpdateDownloader.State, onClick: () -> Unit) {
    val stage = if (download.version == version) download.stage else AppUpdateDownloader.Stage.Available
    val label = when (stage) {
        AppUpdateDownloader.Stage.Downloading -> stringResource(MR.strings.app_update_downloading, version)
        AppUpdateDownloader.Stage.Downloaded -> stringResource(MR.strings.app_update_downloaded, version)
        else -> stringResource(MR.strings.app_update_ready, version)
    }
    IconButton(onClick = onClick) {
        if (stage == AppUpdateDownloader.Stage.Downloading) {
            CircularProgressIndicator(
                progress = { download.progress },
                strokeWidth = 3.dp,
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                modifier = Modifier.size(34.dp),
            )
            Icon(
                imageVector = MaterialSymbols.Rounded.Download,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            return@IconButton
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        ) {
            Icon(
                imageVector = if (stage == AppUpdateDownloader.Stage.Downloaded) {
                    MaterialSymbols.Rounded.Check
                } else {
                    MaterialSymbols.Rounded.Download
                },
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun currentGreeting() = when (LocalTime.now().hour) {
    in 4..10 -> MR.strings.greeting_morning
    in 11..14 -> MR.strings.greeting_noon
    in 15..17 -> MR.strings.greeting_afternoon
    in 18..23 -> MR.strings.greeting_night
    else -> MR.strings.greeting_late
}

@Composable
private fun LibrarySelectionToolbar(
    selectedCount: Int,
    onClickUnselectAll: () -> Unit,
    onClickSelectAll: () -> Unit,
    onClickInvertSelection: () -> Unit,
) {
    AppBar(
        titleContent = { Text(text = "$selectedCount") },
        actions = {
            AppBarActions(
                listOf(
                    AppBar.Action(
                        title = stringResource(MR.strings.action_select_all),
                        icon = MaterialSymbols.Rounded.SelectAll,
                        onClick = onClickSelectAll,
                    ),
                    AppBar.Action(
                        title = stringResource(MR.strings.action_select_inverse),
                        icon = MaterialSymbols.Rounded.FlipToBack,
                        onClick = onClickInvertSelection,
                    ),
                ),
            )
        },
        isActionMode = true,
        onCancelActionMode = onClickUnselectAll,
    )
}

@Immutable
data class LibraryToolbarTitle(
    val text: String,
    val numberOfManga: Int? = null,
)
