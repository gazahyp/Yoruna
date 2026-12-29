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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.kevinnzou.web.LoadingState
import eu.kanade.presentation.components.DropdownMenu
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.ArrowBack
import mihon.icons.materialsymbols.automirroredrounded.ArrowForward
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Error
import mihon.icons.materialsymbols.rounded.GppBad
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
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WebTopBar(
    title: String?,
    url: String,
    isLoading: Boolean,
    onClose: () -> Unit,
    onCloseTab: (() -> Unit)?,
    onReload: () -> Unit,
    onStop: () -> Unit,
    adCount: Int,
    isBlockingAds: Boolean,
    onBlockAds: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uri = remember(url) { url.toUri() }
    val isSecure = uri.scheme == "https"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(
                WindowInsets.systemBarsIgnoringVisibility.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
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
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val host = uri.host?.removePrefix("www.") ?: url
            AdShield(host, adCount, isBlockingAds, onBlockAds)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp, end = 12.dp),
            ) {
                Text(
                    text = title?.takeIf { it.isNotBlank() } ?: host,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isSecure) {
                        Icon(
                            imageVector = MaterialSymbols.Rounded.Error,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(12.dp),
                        )
                    }
                    Text(
                        text = host,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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

/** Shield with the number of ads kept away. A tap opens the switch for this site. */
@Composable
private fun AdShield(host: String, count: Int, isBlocking: Boolean, onBlock: (Boolean) -> Unit) {
    var showMenu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { showMenu = true }) {
            BadgedBox(
                badge = {
                    if (isBlocking && count > 0) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Text(text = if (count > 99) "99+" else count.toString())
                        }
                    }
                },
            ) {
                Icon(
                    imageVector = with(MaterialSymbols.Rounded) { if (isBlocking) VerifiedUser else GppBad },
                    contentDescription = stringResource(MR.strings.web_ads_block),
                    tint = if (isBlocking) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            offset = DpOffset(0.dp, 4.dp),
        ) {
            DropdownMenuItem(
                text = {
                    Column {
                        Text(text = stringResource(MR.strings.web_ads_block))
                        Text(
                            text = if (isBlocking) {
                                stringResource(MR.strings.web_ads_blocked, count)
                            } else {
                                stringResource(MR.strings.web_ads_off, host)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                trailingIcon = { Switch(checked = isBlocking, onCheckedChange = null) },
                onClick = {
                    showMenu = false
                    onBlock(!isBlocking)
                },
            )
        }
    }
}

/** Pill with the page actions, in reach of the thumb. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WebBottomBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onShare: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onClearCookies: () -> Unit,
    onFullScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMenu by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(
                WindowInsets.systemBarsIgnoringVisibility.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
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
                        text = { Text(text = stringResource(MR.strings.action_webview_fullscreen)) },
                        onClick = {
                            showMenu = false
                            onFullScreen()
                        },
                    )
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

/** Small button on top of a page that fills the screen. */
@Composable
internal fun LeaveFullScreen(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(16.dp)
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f))
            .clickable(onClick = onClick),
    ) {
        Icon(
            imageVector = MaterialSymbols.Rounded.Close,
            contentDescription = stringResource(MR.strings.action_webview_leave_fullscreen),
            modifier = Modifier.size(20.dp),
        )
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
    WebMessage(
        visible = visible,
        icon = MaterialSymbols.Rounded.Info,
        text = stringResource(MR.strings.information_cloudflare_help),
        onOpen = onOpen,
        onClose = onClose,
        modifier = modifier,
    )
}

/** Says which page was kept closed, with a way to open it after all. No [host] means no message. */
@Composable
internal fun BlockedPageMessage(
    host: String?,
    isPopup: Boolean,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Keeps the text while the message fades out
    var text by remember { mutableStateOf("") }
    if (host != null) {
        text = stringResource(if (isPopup) MR.strings.web_popup_blocked else MR.strings.web_ad_page_blocked, host)
    }
    WebMessage(
        visible = host != null,
        icon = MaterialSymbols.Rounded.VerifiedUser,
        text = text,
        onOpen = onOpen,
        onClose = onClose,
        modifier = modifier,
    )
}

@Composable
private fun WebMessage(
    visible: Boolean,
    icon: ImageVector,
    text: String,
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
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = text,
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
