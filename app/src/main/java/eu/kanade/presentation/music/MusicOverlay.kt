package eu.kanade.presentation.music

import android.annotation.SuppressLint
import android.content.Context
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.isVisible
import coil3.compose.AsyncImage
import eu.kanade.presentation.webview.WebStatusCover
import eu.kanade.tachiyomi.ui.music.MusicPlayer
import eu.kanade.tachiyomi.ui.music.MusicTrack
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.view.setComposeContent
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.ArrowBack
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.KeyboardArrowDown
import mihon.icons.materialsymbols.rounded.MusicNote
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.rounded.SkipNext
import mihon.icons.materialsymbols.rounded.SkipPrevious
import mihon.icons.materialsymbols.roundedfilled.Pause
import mihon.icons.materialsymbols.roundedfilled.PlayArrow
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.glass.bouncyPress
import tachiyomi.presentation.core.components.glass.glassEdge
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/**
 * Puts the music bubble and the music page over everything in this activity. Call it after the content is set.
 *
 * @param onlyWithTrack keeps the bubble away while nothing plays, for screens that should stay clear.
 */
fun ComponentActivity.addMusicOverlay(onlyWithTrack: Boolean = false) {
    val view = ComposeView(this)
    view.setComposeContent { MusicOverlay(appGraph.musicPlayer, onlyWithTrack) }
    addContentView(
        view,
        FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT),
    )
}

@Composable
private fun MusicOverlay(player: MusicPlayer, onlyWithTrack: Boolean) {
    val context = LocalContext.current
    val preferences = remember { context.appGraph.uiPreferences }
    val isBubbleEnabled by preferences.musicBubble.collectAsState()
    // The welcome steps come first
    val isReady by remember { context.appGraph.basePreferences.shownOnboardingFlow }.collectAsState()

    Box(modifier = Modifier.fillMaxSize()) {
        val track = player.track
        if (isReady && isBubbleEnabled && !player.isOpen && (track != null || !onlyWithTrack)) {
            MovableBubble(
                player = player,
                track = track,
                initialPosition = Offset(preferences.musicBubbleX.get(), preferences.musicBubbleY.get()),
                onPositionChange = {
                    preferences.musicBubbleX.set(it.x)
                    preferences.musicBubbleY.set(it.y)
                },
            )
        }
        if (player.isStarted) MusicPage(player)
    }
}

@Composable
private fun MovableBubble(
    player: MusicPlayer,
    track: MusicTrack?,
    initialPosition: Offset,
    onPositionChange: (Offset) -> Unit,
) {
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
    val direction = LocalLayoutDirection.current
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = insets.calculateStartPadding(direction) + EdgeGap,
                end = insets.calculateEndPadding(direction) + EdgeGap,
                top = insets.calculateTopPadding() + EdgeGap,
                bottom = insets.calculateBottomPadding() + EdgeGap,
            ),
    ) {
        val density = LocalDensity.current
        val free = with(density) {
            Offset(
                (constraints.maxWidth - BubbleSize.toPx()).coerceAtLeast(1f),
                (constraints.maxHeight - BubbleSize.toPx()).coerceAtLeast(1f),
            )
        }
        val currentFree by rememberUpdatedState(free)
        var position by remember { mutableStateOf(initialPosition) }
        var isDragged by remember { mutableStateOf(false) }
        var showCard by remember { mutableStateOf(false) }
        // Changes with every touch, which keeps the card up a while longer
        var touches by remember { mutableIntStateOf(0) }

        LaunchedEffect(track == null) { if (track == null) showCard = false }
        LaunchedEffect(showCard, touches) {
            if (showCard) {
                delay(CARD_TIME)
                showCard = false
            }
        }

        val pixels = {
            IntOffset((position.x * free.x).roundToInt(), (position.y * free.y).roundToInt())
        }
        val cardAbove = position.y > 0.5f
        AnimatedVisibility(
            visible = showCard && !isDragged,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier.offset {
                val room = (constraints.maxWidth - CardWidth.toPx()).coerceAtLeast(0f)
                val gap = 10.dp.toPx()
                val y = if (cardAbove) pixels().y - gap - CardHeight.toPx() else pixels().y + BubbleSize.toPx() + gap
                IntOffset(
                    (pixels().x + BubbleSize.toPx() / 2 - CardWidth.toPx() / 2).coerceIn(0f, room).roundToInt(),
                    y.roundToInt(),
                )
            },
        ) {
            if (track != null) {
                PlayerCard(
                    track = track,
                    onOpen = {
                        showCard = false
                        player.open()
                    },
                    onPrevious = {
                        touches++
                        player.previous()
                    },
                    onTogglePlay = {
                        touches++
                        player.togglePlay()
                    },
                    onNext = {
                        touches++
                        player.next()
                    },
                    onStop = player::stop,
                )
            }
        }

        val scale by animateFloatAsState(
            targetValue = if (isDragged) 1.15f else 1f,
            animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
            label = "musicBubbleScale",
        )
        Bubble(
            track = track,
            onClick = {
                if (track == null) player.open() else showCard = !showCard
            },
            modifier = Modifier
                .offset { pixels() }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .pointerInput(Unit) {
                    val settle = {
                        isDragged = false
                        onPositionChange(position)
                    }
                    detectDragGestures(
                        onDragStart = { isDragged = true },
                        onDragEnd = settle,
                        onDragCancel = settle,
                    ) { change, drag ->
                        change.consume()
                        position = Offset(
                            (position.x + drag.x / currentFree.x).coerceIn(0f, 1f),
                            (position.y + drag.y / currentFree.y).coerceIn(0f, 1f),
                        )
                    }
                },
        )
    }
}

@Composable
private fun Bubble(track: MusicTrack?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val label = stringResource(MR.strings.label_music)
    Box(
        modifier = modifier
            .size(BubbleSize)
            .semantics { contentDescription = label }
            .bouncyPress(interactionSource)
            .shadow(6.dp, CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
            .glassEdge(CircleShape)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (track == null) {
            Icon(
                imageVector = MaterialSymbols.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            return@Box
        }
        Artwork(track, CircleShape, Modifier.size(BubbleSize - 10.dp))
        if (!track.isPlaying) {
            Box(
                modifier = Modifier
                    .size(BubbleSize - 10.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(MaterialSymbols.RoundedFilled.Pause, contentDescription = null, tint = Color.White)
            }
        }
        CircularProgressIndicator(
            progress = { track.progress },
            modifier = Modifier.size(BubbleSize - 2.dp),
            strokeWidth = 2.5.dp,
            trackColor = Color.Transparent,
        )
    }
}

@Composable
private fun PlayerCard(
    track: MusicTrack,
    onOpen: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onStop: () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = Modifier
            .width(CardWidth)
            .height(CardHeight)
            .shadow(10.dp, shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
            .glassEdge(shape)
            .clip(shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(start = 12.dp, top = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(track, RoundedCornerShape(14.dp), Modifier.size(48.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onStop) {
                Icon(MaterialSymbols.Rounded.Close, stringResource(MR.strings.action_music_stop))
            }
        }
        LinearProgressIndicator(
            progress = { track.progress },
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 8.dp, end = 14.dp)
                .height(3.dp),
            drawStopIndicator = {},
        )
        Row(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrevious) {
                Icon(MaterialSymbols.Rounded.SkipPrevious, stringResource(MR.strings.action_music_previous))
            }
            IconButton(onClick = onTogglePlay) {
                Icon(
                    imageVector = if (track.isPlaying) {
                        MaterialSymbols.RoundedFilled.Pause
                    } else {
                        MaterialSymbols.RoundedFilled.PlayArrow
                    },
                    contentDescription = stringResource(
                        if (track.isPlaying) MR.strings.action_pause else MR.strings.action_music_play,
                    ),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp),
                )
            }
            IconButton(onClick = onNext) {
                Icon(MaterialSymbols.Rounded.SkipNext, stringResource(MR.strings.action_music_next))
            }
        }
    }
}

@Composable
private fun Artwork(track: MusicTrack, shape: Shape, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = MaterialSymbols.Rounded.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        AsyncImage(
            model = track.artwork,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** The page of the music service. While closed it waits below the screen, since a removed page would fall silent. */
@Composable
private fun MusicPage(player: MusicPlayer) {
    val context = LocalContext.current
    val container = remember { MusicContainer(context, player) }
    DisposableEffect(container) {
        onDispose { player.detachFrom(container) }
    }

    val hidden by animateFloatAsState(
        targetValue = if (player.isOpen) 0f else 1f,
        animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow),
        label = "musicPage",
    )
    if (player.isOpen) {
        BackHandler { if (!player.goBack()) player.close() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = hidden * size.height }
            .then(
                if (player.isOpen) {
                    Modifier.pointerInput(Unit) {}
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            )
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = player::close) {
                Icon(MaterialSymbols.Rounded.KeyboardArrowDown, stringResource(MR.strings.action_close))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(MR.strings.label_music),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = player.url.toUri().host.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { player.goBack() }) {
                Icon(
                    MaterialSymbols.AutoMirroredRounded.ArrowBack,
                    stringResource(MR.strings.action_webview_back),
                )
            }
            IconButton(onClick = { player.goHome() }) {
                Icon(MaterialSymbols.Rounded.Refresh, stringResource(MR.strings.action_webview_refresh))
            }
        }
        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                factory = { container },
                update = { it.isVisible = true },
                modifier = Modifier.fillMaxSize(),
            )
            WebStatusCover(
                hasContent = player.hasContent,
                failure = player.failure,
                host = player.url.toUri().host ?: player.url,
                attempt = player.attempt,
                isSwitchingDns = player.isSwitchingDns,
                onRetry = { player.retry() },
                onSwitchDns = player::switchDns.takeIf { player.failure != null && player.canSwitchDns() },
                onOpenInBrowser = { context.openInBrowser(player.url) },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Takes the page over as soon as its own window shows. The page then goes straight from one visible window to the next;
 * in between it would count as hidden, and the music stops.
 */
@SuppressLint("ViewConstructor")
private class MusicContainer(context: Context, private val player: MusicPlayer) : FrameLayout(context) {
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) player.attachTo(this)
    }
}

private val BubbleSize: Dp = 50.dp
private val EdgeGap = 8.dp
private val CardWidth = 292.dp
private val CardHeight = 136.dp
private val CARD_TIME = 7.seconds
