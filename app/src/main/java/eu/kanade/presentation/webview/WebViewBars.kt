package eu.kanade.presentation.webview

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.kevinnzou.web.LoadingState
import eu.kanade.presentation.components.DropdownMenu
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.ArrowBack
import mihon.icons.materialsymbols.automirroredrounded.ArrowForward
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Error
import mihon.icons.materialsymbols.rounded.Info
import mihon.icons.materialsymbols.rounded.MoreVert
import mihon.icons.materialsymbols.rounded.Public
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.rounded.Share
import mihon.icons.materialsymbols.rounded.TabClose
import mihon.icons.materialsymbols.rounded.VerifiedUser
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.glass.glassEdge
import tachiyomi.presentation.core.i18n.stringResource

/** Close button and an address pill with the page title, the site and reload. */
@Composable
internal fun WebTopBar(
    title: String?,
    url: String,
    isLoading: Boolean,
    onClose: () -> Unit,
    onCloseTab: (() -> Unit)?,
    onReload: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uri = remember(url) { url.toUri() }
    val isSecure = uri.scheme == "https"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(
                WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BarButton(MaterialSymbols.Rounded.Close, stringResource(MR.strings.action_close), onClose)

        Row(
            modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .barPill()
                .padding(start = 16.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isSecure) {
                    MaterialSymbols.Rounded.VerifiedUser
                } else {
                    MaterialSymbols.Rounded.Error
                },
                contentDescription = null,
                tint = if (isSecure) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                val host = uri.host?.removePrefix("www.") ?: url
                Text(
                    text = title?.takeIf { it.isNotBlank() } ?: host,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = host,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isLoading) {
                BarButton(MaterialSymbols.Rounded.Close, stringResource(MR.strings.action_cancel), onStop)
            } else {
                BarButton(MaterialSymbols.Rounded.Refresh, stringResource(MR.strings.action_webview_refresh), onReload)
            }
        }

        if (onCloseTab != null) {
            BarButton(
                MaterialSymbols.Rounded.TabClose,
                stringResource(MR.strings.action_webview_close_tab),
                onCloseTab,
            )
        }
    }
}

/** Pill with the page actions, in reach of the thumb. */
@Composable
internal fun WebBottomBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onShare: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onClearCookies: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMenu by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(
                WindowInsets.systemBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .height(54.dp)
                .barPill()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarButton(
                MaterialSymbols.AutoMirroredRounded.ArrowBack,
                stringResource(MR.strings.action_webview_back),
                onBack,
                enabled = canGoBack,
            )
            BarButton(
                MaterialSymbols.AutoMirroredRounded.ArrowForward,
                stringResource(MR.strings.action_webview_forward),
                onForward,
                enabled = canGoForward,
            )
            BarButton(MaterialSymbols.Rounded.Share, stringResource(MR.strings.action_share), onShare)
            BarButton(
                MaterialSymbols.Rounded.Public,
                stringResource(MR.strings.action_open_in_browser),
                onOpenInBrowser,
            )
            Box {
                BarButton(
                    MaterialSymbols.Rounded.MoreVert,
                    stringResource(MR.strings.action_menu_overflow_description),
                    { showMenu = true },
                )
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(text = stringResource(MR.strings.pref_clear_cookies)) },
                        onClick = {
                            showMenu = false
                            onClearCookies()
                        },
                    )
                }
            }
        }
    }
}

/** Thin line over the top of the page. It never moves the page. */
@Composable
internal fun WebProgress(loadingState: LoadingState, modifier: Modifier = Modifier) {
    // Keeps the line full while it fades out
    var target by remember { mutableFloatStateOf(0f) }
    target = when (loadingState) {
        is LoadingState.Initializing -> 0f
        is LoadingState.Loading -> loadingState.progress
        is LoadingState.Finished -> 1f
    }
    val progress by animateFloatAsState(target, label = "webProgress")

    AnimatedVisibility(
        visible = loadingState !is LoadingState.Finished,
        modifier = modifier,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp),
            trackColor = Color.Transparent,
            drawStopIndicator = {},
        )
    }
}

/** Hint for sites with a robot check, on top of the page instead of pushing it down. */
@Composable
internal fun CloudflareHelp(
    visible: Boolean,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
    ) {
        val shape = MaterialTheme.shapes.large
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .glassEdge(shape)
                .clickable(onClick = onOpen)
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = MaterialSymbols.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(MR.strings.information_cloudflare_help),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            )
            BarButton(MaterialSymbols.Rounded.Close, stringResource(MR.strings.action_close), onClose)
        }
    }
}

@Composable
private fun BarButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(imageVector = icon, contentDescription = description)
    }
}

@Composable
private fun Modifier.barPill(): Modifier {
    return this
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .glassEdge(CircleShape)
}
