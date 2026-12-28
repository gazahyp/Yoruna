package eu.kanade.presentation.webview

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import kotlinx.coroutines.delay
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.CloudOff
import mihon.icons.materialsymbols.rounded.GppBad
import mihon.icons.materialsymbols.rounded.HourglassEmpty
import mihon.icons.materialsymbols.rounded.Public
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.rounded.WifiOff
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.glass.glassEdge
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Duration.Companion.seconds

/** Why a page can't be shown. */
enum class WebFailure(
    internal val icon: ImageVector,
    internal val title: StringResource,
    internal val text: StringResource,
) {
    OFFLINE(MaterialSymbols.Rounded.WifiOff, MR.strings.web_offline, MR.strings.web_offline_info),
    UNREACHABLE(MaterialSymbols.Rounded.CloudOff, MR.strings.web_unreachable, MR.strings.web_unreachable_info),
    UNSAFE(MaterialSymbols.Rounded.GppBad, MR.strings.web_unsafe, MR.strings.web_unsafe_info),
    CRASHED(MaterialSymbols.Rounded.Refresh, MR.strings.web_crashed, MR.strings.web_crashed_info),
}

private sealed interface WebStatus {
    data object Opening : WebStatus
    data object Slow : WebStatus
    data class Failed(val failure: WebFailure) : WebStatus
}

/**
 * Covers the page until there is something to see, so that a page that doesn't load is never just an empty screen.
 *
 * @param attempt changes when the page is opened again, which starts the waiting time over.
 * @param onSwitchDns null when another DNS can't be tried.
 */
@Composable
internal fun WebStatusCover(
    hasContent: Boolean,
    failure: WebFailure?,
    host: String,
    attempt: Int,
    isSwitchingDns: Boolean,
    onRetry: () -> Unit,
    onSwitchDns: (() -> Unit)?,
    onOpenInBrowser: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isSlow by remember(attempt, host) { mutableStateOf(false) }
    LaunchedEffect(attempt, host, hasContent) {
        if (!hasContent) {
            delay(SLOW_AFTER)
            isSlow = true
        }
    }

    AnimatedVisibility(
        visible = !hasContent || failure != null,
        modifier = modifier,
        enter = EnterTransition.None,
        exit = fadeOut(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                // Keeps touches away from the hidden page
                .pointerInput(Unit) {},
            contentAlignment = Alignment.Center,
        ) {
            val status = when {
                failure != null -> WebStatus.Failed(failure)
                isSlow -> WebStatus.Slow
                else -> WebStatus.Opening
            }
            AnimatedContent(
                targetState = status,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                contentAlignment = Alignment.Center,
                label = "webStatus",
            ) { target ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 32.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when (target) {
                        WebStatus.Opening -> Opening(host)
                        WebStatus.Slow -> Problem(
                            icon = MaterialSymbols.Rounded.HourglassEmpty,
                            title = stringResource(MR.strings.web_slow),
                            text = stringResource(MR.strings.web_slow_info, host),
                            isSwitchingDns = isSwitchingDns,
                            onRetry = onRetry,
                            onSwitchDns = onSwitchDns,
                            onOpenInBrowser = onOpenInBrowser,
                        )
                        is WebStatus.Failed -> Problem(
                            icon = target.failure.icon,
                            title = stringResource(target.failure.title),
                            text = stringResource(target.failure.text, host),
                            isSwitchingDns = isSwitchingDns,
                            onRetry = onRetry,
                            onSwitchDns = onSwitchDns.takeIf { target.failure in DNS_FAILURES },
                            onOpenInBrowser = onOpenInBrowser.takeIf { target.failure != WebFailure.OFFLINE },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Opening(host: String) {
    Box(contentAlignment = Alignment.Center) {
        CircularProgressIndicator(modifier = Modifier.size(84.dp), strokeWidth = 3.dp)
        StatusIcon(MaterialSymbols.Rounded.Public)
    }
    Text(
        text = stringResource(MR.strings.web_opening, host),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 20.dp),
    )
}

@Composable
private fun Problem(
    icon: ImageVector,
    title: String,
    text: String,
    isSwitchingDns: Boolean,
    onRetry: () -> Unit,
    onSwitchDns: (() -> Unit)?,
    onOpenInBrowser: (() -> Unit)?,
) {
    StatusIcon(icon)
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 20.dp),
    )
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .padding(top = 8.dp, bottom = 24.dp)
            .widthIn(max = 360.dp),
    )
    Column(
        modifier = Modifier.widthIn(max = 300.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Button(onClick = onRetry, enabled = !isSwitchingDns, modifier = Modifier.fillMaxWidth()) {
            Text(text = stringResource(MR.strings.action_retry))
        }
        if (onSwitchDns != null || isSwitchingDns) {
            FilledTonalButton(
                onClick = { onSwitchDns?.invoke() },
                enabled = !isSwitchingDns,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(
                        if (isSwitchingDns) MR.strings.web_dns_testing else MR.strings.action_web_other_dns,
                    ),
                )
            }
        }
        if (onOpenInBrowser != null) {
            TextButton(onClick = onOpenInBrowser, modifier = Modifier.fillMaxWidth()) {
                Text(text = stringResource(MR.strings.action_open_in_browser))
            }
        }
    }
}

@Composable
private fun StatusIcon(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .glassEdge(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(30.dp),
        )
    }
}

private val DNS_FAILURES = setOf(WebFailure.UNREACHABLE, WebFailure.UNSAFE)
private val SLOW_AFTER = 12.seconds
