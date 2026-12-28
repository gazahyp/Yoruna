package eu.kanade.presentation.music

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.round
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.isVisible
import coil3.compose.AsyncImage
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.webview.WebStatusCover
import eu.kanade.tachiyomi.ui.music.Lyrics
import eu.kanade.tachiyomi.ui.music.LyricsState
import eu.kanade.tachiyomi.ui.music.MusicPlayer
import eu.kanade.tachiyomi.ui.music.MusicTrack
import eu.kanade.tachiyomi.ui.music.SleepTimer
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.view.setComposeContent
import kotlinx.coroutines.delay
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.ArrowBack
import mihon.icons.materialsymbols.rounded.Bedtime
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.KeyboardArrowDown
import mihon.icons.materialsymbols.rounded.MusicNote
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.rounded.Repeat
import mihon.icons.materialsymbols.rounded.RepeatOne
import mihon.icons.materialsymbols.rounded.SkipNext
import mihon.icons.materialsymbols.rounded.SkipPrevious
import mihon.icons.materialsymbols.rounded.VolumeOff
import mihon.icons.materialsymbols.rounded.VolumeUp
import mihon.icons.materialsymbols.roundedfilled.Pause
import mihon.icons.materialsymbols.roundedfilled.PlayArrow
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.glass.bouncyPress
import tachiyomi.presentation.core.components.glass.glassEdge
import tachiyomi.presentation.core.components.material.Slider
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import mihon.icons.materialsymbols.rounded.Lyrics as LyricsIcon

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
    val context = LocalContext.current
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
        var isResting by remember { mutableStateOf(false) }
        val lyricsPreference = remember { context.appGraph.uiPreferences.musicLyrics }
        val showsLyrics by lyricsPreference.collectAsState()
        var showsTimer by remember { mutableStateOf(false) }
        val cardHeight by animateDpAsState(
            targetValue = CardHeight + when {
                showsTimer -> TimerHeight
                showsLyrics -> LyricsHeight
                else -> 0.dp
            },
            animationSpec = spring(dampingRatio = 0.8f, stiffness = 380f),
            label = "musicCardHeight",
        )

        LaunchedEffect(track == null) { if (track == null) showCard = false }
        LaunchedEffect(showCard) { if (!showCard) showsTimer = false }
        LaunchedEffect(showCard, touches, showsLyrics) {
            // Lyrics are there to stay and read
            if (showCard && !showsLyrics) {
                delay(CARD_TIME)
                showCard = false
            }
        }

        LaunchedEffect(showCard, isDragged) {
            isResting = false
            if (!showCard && !isDragged) {
                delay(REST_TIME)
                isResting = true
            }
        }

        // The bubble itself grows into the card and back
        val grow = animateFloatAsState(
            targetValue = if (showCard) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
            label = "musicBubbleGrow",
        )
        val hasCard by remember { derivedStateOf { showCard || grow.value > 0.01f } }
        val bubbleOffset = { Offset(position.x * free.x, position.y * free.y) }
        val cardOffset = {
            with(density) {
                val half = BubbleSize.toPx() / 2
                val roomX = (constraints.maxWidth - CardWidth.toPx()).coerceAtLeast(0f)
                val roomY = (constraints.maxHeight - cardHeight.toPx()).coerceAtLeast(0f)
                Offset(
                    (position.x * free.x + half - CardWidth.toPx() / 2).coerceIn(0f, roomX),
                    (position.y * free.y + half - CardHeight.toPx() / 2).coerceIn(0f, roomY),
                )
            }
        }
        BackHandler(enabled = showCard) { showCard = false }
        val scale by animateFloatAsState(
            targetValue = if (isDragged) 1.15f else 1f,
            animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
            label = "musicBubbleScale",
        )
        // At rest it makes room for the page: at the side of the screen it hides, elsewhere it fades
        val hidingShift = with(density) {
            hidingShift(
                x = position.x,
                freeWidth = free.x,
                startGap = (insets.calculateStartPadding(direction) + EdgeGap).toPx(),
                endGap = (insets.calculateEndPadding(direction) + EdgeGap).toPx(),
                bubbleSize = BubbleSize.toPx(),
            )
        }
        val shift by animateFloatAsState(
            targetValue = if (isResting) hidingShift else 0f,
            animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow),
            label = "musicBubbleShift",
        )
        val visibility by animateFloatAsState(
            targetValue = when {
                !isResting -> 1f
                hidingShift != 0f -> 0.85f
                else -> 0.35f
            },
            animationSpec = tween(REST_FADE_MILLIS),
            label = "musicBubbleVisibility",
        )
        val currentCardOffset by rememberUpdatedState(cardOffset)
        Bubble(
            track = track,
            grow = { grow.value },
            cardHeight = { cardHeight },
            isCard = showCard,
            onClick = {
                if (track == null) player.open() else showCard = true
            },
            modifier = Modifier
                .offset { lerp(bubbleOffset(), cardOffset(), grow.value).round() }
                .graphicsLayer {
                    translationX = shift
                    scaleX = scale
                    scaleY = scale
                    alpha = visibility
                }
                // Without this, a drag from the edge counts as "back"
                .systemGestureExclusion()
                .pointerInput(Unit) {
                    val settle = {
                        isDragged = false
                        onPositionChange(position)
                    }
                    detectDragGestures(
                        onDragStart = { touch ->
                            if (showCard) {
                                // The card shrinks to a bubble under the finger
                                val target = currentCardOffset() + touch - Offset(1f, 1f) * (BubbleSize.toPx() / 2)
                                position = Offset(
                                    (target.x / currentFree.x).coerceIn(0f, 1f),
                                    (target.y / currentFree.y).coerceIn(0f, 1f),
                                )
                                showCard = false
                            }
                            isDragged = true
                        },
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
        ) {
            if (track != null && hasCard) {
                PlayerCard(
                    track = track,
                    volume = player.volume,
                    isRepeating = player.isRepeating,
                    hasSleepTimer = player.sleepTimer != null,
                    showsLyrics = showsLyrics,
                    onVolumeChange = {
                        touches++
                        player.changeVolume(it)
                    },
                    onToggleMute = {
                        touches++
                        player.toggleMute()
                    },
                    onToggleRepeat = {
                        touches++
                        player.toggleRepeat()
                    },
                    onToggleLyrics = {
                        touches++
                        showsTimer = false
                        lyricsPreference.set(!showsLyrics)
                    },
                    onToggleTimer = {
                        touches++
                        showsTimer = !showsTimer
                    },
                    onShrink = { showCard = false },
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
                    modifier = Modifier.graphicsLayer { alpha = ((grow.value - 0.35f) / 0.65f).coerceIn(0f, 1f) },
                ) {
                    if (showsTimer) {
                        SleepPanel(
                            timer = player.sleepTimer,
                            onSelect = { minutes ->
                                touches++
                                if (minutes == null) player.sleepAfterSong() else player.sleepAfter(minutes)
                            },
                            onCancel = {
                                touches++
                                player.cancelSleep()
                            },
                        )
                    } else if (showsLyrics) {
                        LaunchedEffect(track.title, track.artist, track.duration > 0) {
                            if (track.duration > 0) player.loadLyrics()
                        }
                        LyricsPanel(player.lyrics, track, onRetry = player::loadLyrics)
                    }
                }
            }
        }
    }
}

/** How far the bubble moves out of the screen to hide, or 0 when it isn't at a side. All in pixels. */
internal fun hidingShift(x: Float, freeWidth: Float, startGap: Float, endGap: Float, bubbleSize: Float): Float {
    val hidden = bubbleSize * HIDDEN_PART
    return when {
        x <= SIDE_PART -> -(x * freeWidth + startGap + hidden)
        x >= 1f - SIDE_PART -> (1f - x) * freeWidth + endGap + hidden
        else -> 0f
    }
}

/**
 * The bubble, which becomes a card with [content] while [grow] goes from 0 to 1. The picture of the song stays and only
 * moves a little.
 */
@Composable
private fun Bubble(
    track: MusicTrack?,
    grow: () -> Float,
    cardHeight: () -> Dp,
    isCard: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val label = stringResource(MR.strings.label_music)
    Box(
        modifier = modifier
            .layout { measurable, _ ->
                val size = Constraints.fixed(
                    lerp(BubbleSize, CardWidth, grow()).roundToPx(),
                    lerp(BubbleSize, cardHeight(), grow()).roundToPx(),
                )
                val placeable = measurable.measure(size)
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .then(if (isCard) Modifier else Modifier.semantics { contentDescription = label })
            .bouncyPress(interactionSource)
            .shadow(6.dp, BubbleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, BubbleShape)
            .glassEdge(BubbleShape)
            .clip(BubbleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !isCard,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            ),
    ) {
        if (track == null) {
            Icon(
                imageVector = MaterialSymbols.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(24.dp),
            )
            return@Box
        }
        Box(
            modifier = Modifier
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .size(CardWidth, cardHeight()),
        ) {
            content()
        }
        Artwork(
            track = track,
            shape = RectangleShape,
            modifier = Modifier
                .offset { lerp(BubbleArtGap, CardArtGap, grow()).roundToPx().let { IntOffset(it, it) } }
                .size(ArtSize)
                .graphicsLayer {
                    shape = RoundedCornerShape(lerp(ArtSize / 2, CardArtCorner, grow().coerceIn(0f, 1f)))
                    clip = true
                },
        )
        Box(
            modifier = Modifier
                .size(BubbleSize)
                .graphicsLayer { alpha = (1f - grow() * 3f).coerceIn(0f, 1f) },
            contentAlignment = Alignment.Center,
        ) {
            if (!track.isPlaying) {
                Box(
                    modifier = Modifier
                        .size(ArtSize)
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
}

@Composable
private fun PlayerCard(
    track: MusicTrack,
    volume: Int,
    isRepeating: Boolean,
    hasSleepTimer: Boolean,
    showsLyrics: Boolean,
    onVolumeChange: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleLyrics: () -> Unit,
    onToggleTimer: () -> Unit,
    onShrink: () -> Unit,
    onOpen: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    panel: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(start = CardArtGap, top = CardArtGap, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The picture itself belongs to the bubble
            Box(
                modifier = Modifier
                    .size(ArtSize)
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        onClickLabel = stringResource(MR.strings.action_close),
                        onClick = onShrink,
                    ),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp, end = 4.dp),
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(),
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HeaderToggle(MaterialSymbols.Rounded.LyricsIcon, MR.strings.music_lyrics, showsLyrics, onToggleLyrics)
            HeaderToggle(MaterialSymbols.Rounded.Bedtime, MR.strings.music_sleep, hasSleepTimer, onToggleTimer)
            IconButton(onClick = onStop, modifier = Modifier.size(HeaderButton)) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Close,
                    contentDescription = stringResource(MR.strings.action_music_stop),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        LinearProgressIndicator(
            progress = { track.progress },
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 7.dp, end = 12.dp)
                .height(3.dp),
            drawStopIndicator = {},
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(ControlsHeight)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onToggleMute, modifier = Modifier.size(SmallButton)) {
                Icon(
                    imageVector = if (volume > 0) {
                        MaterialSymbols.Rounded.VolumeUp
                    } else {
                        MaterialSymbols.Rounded.VolumeOff
                    },
                    contentDescription = stringResource(
                        if (volume > 0) MR.strings.action_music_mute else MR.strings.action_music_unmute,
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            val volumeLabel = stringResource(MR.strings.music_volume)
            val sliderColors = SliderDefaults.colors()
            Slider(
                value = volume,
                onValueChange = onVolumeChange,
                valueRange = 0..100,
                steps = 0,
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .semantics { contentDescription = volumeLabel },
                thumb = { Box(Modifier.size(12.dp).background(sliderColors.thumbColor, CircleShape)) },
                track = {
                    SliderDefaults.Track(
                        sliderState = it,
                        modifier = Modifier.height(3.dp),
                        colors = sliderColors,
                        drawStopIndicator = null,
                        thumbTrackGapSize = 0.dp,
                    )
                },
            )
            IconButton(onClick = onPrevious, modifier = Modifier.size(SmallButton)) {
                Icon(MaterialSymbols.Rounded.SkipPrevious, stringResource(MR.strings.action_music_previous))
            }
            IconButton(onClick = onTogglePlay, modifier = Modifier.size(40.dp)) {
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
                    modifier = Modifier.size(28.dp),
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(SmallButton)) {
                Icon(MaterialSymbols.Rounded.SkipNext, stringResource(MR.strings.action_music_next))
            }
            IconToggleButton(
                checked = isRepeating,
                onCheckedChange = { onToggleRepeat() },
                modifier = Modifier.size(SmallButton),
            ) {
                Icon(
                    imageVector = if (isRepeating) {
                        MaterialSymbols.Rounded.RepeatOne
                    } else {
                        MaterialSymbols.Rounded.Repeat
                    },
                    contentDescription = stringResource(MR.strings.action_music_repeat),
                    tint = if (isRepeating) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        panel()
    }
}

@Composable
private fun HeaderToggle(icon: ImageVector, label: StringResource, isOn: Boolean, onClick: () -> Unit) {
    IconToggleButton(checked = isOn, onCheckedChange = { onClick() }, modifier = Modifier.size(HeaderButton)) {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(label),
            tint = if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp),
        )
    }
}

/** @param onSelect gets the minutes, or null for the end of the song. */
@Composable
private fun SleepPanel(timer: SleepTimer?, onSelect: (Int?) -> Unit, onCancel: () -> Unit) {
    val now by produceState(SystemClock.elapsedRealtime(), timer) {
        while (true) {
            value = SystemClock.elapsedRealtime()
            delay(1.seconds)
        }
    }
    Column(modifier = Modifier.padding(horizontal = 12.dp)) {
        Text(
            text = when (timer) {
                null -> stringResource(MR.strings.music_sleep_info)
                is SleepTimer.After -> stringResource(MR.strings.music_sleep_left, timer.minutesLeft(now))
                is SleepTimer.EndOfSong -> stringResource(MR.strings.music_sleep_after_song)
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            (SLEEP_MINUTES + null).forEach { minutes ->
                val isSelected = when (timer) {
                    null -> false
                    is SleepTimer.After -> timer.minutes == minutes
                    is SleepTimer.EndOfSong -> minutes == null
                }
                Text(
                    text = minutes?.toString() ?: stringResource(MR.strings.music_sleep_end_of_song),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(if (minutes == null) 1.7f else 1f)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                        )
                        .selectable(selected = isSelected, role = Role.RadioButton) {
                            if (isSelected) onCancel() else onSelect(minutes)
                        }
                        .padding(vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
private fun LyricsPanel(state: LyricsState, track: MusicTrack, onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(LyricsHeight)
            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        val message = when (state) {
            is LyricsState.Ready -> null
            LyricsState.Loading -> MR.strings.music_lyrics_loading
            LyricsState.None -> MR.strings.music_lyrics_none
            LyricsState.Failed -> MR.strings.music_lyrics_failed
        }
        if (message != null) {
            Text(
                text = stringResource(message),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.clickable(enabled = state == LyricsState.Failed, onClick = onRetry),
            )
        } else if (state is LyricsState.Ready) {
            LyricLines(state.lyrics, track)
        }
    }
}

@Composable
private fun LyricLines(lyrics: Lyrics, track: MusicTrack) {
    // The page tells its position once a second, which is too coarse for singing along
    val current by produceState(lyrics.lineAt(track.position), lyrics, track) {
        val start = SystemClock.elapsedRealtime()
        while (true) {
            val passed = if (track.isPlaying) (SystemClock.elapsedRealtime() - start) / 1000.0 else 0.0
            value = lyrics.lineAt(track.position + passed)
            delay(LYRICS_INTERVAL)
        }
    }
    val listState = remember(lyrics) { LazyListState(current.coerceAtLeast(0)) }
    val lineHeight = with(LocalDensity.current) { LyricLineHeight.roundToPx() }
    LaunchedEffect(lyrics, current) {
        // The line before stays in view
        if (lyrics.isSynced && !listState.isScrollInProgress) {
            listState.animateScrollToItem(current.coerceAtLeast(0), -lineHeight)
        }
    }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(lyrics.lines) { index, line ->
            val isCurrent = index == current
            val color by animateColorAsState(
                targetValue = if (isCurrent || !lyrics.isSynced) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                },
                label = "lyricLine",
            )
            Text(
                text = line.text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                color = color,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = LyricLineHeight)
                    .wrapContentHeight(),
            )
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
private val CardWidth = 284.dp
private val CardHeight = 104.dp
private val ControlsHeight = 45.dp
private val TimerHeight = 66.dp
private val LyricsHeight = 88.dp
private val LyricLineHeight = 26.dp
private val SmallButton = 36.dp
private val HeaderButton = 32.dp
private val ArtSize = 40.dp
private val BubbleArtGap = 5.dp
private val CardArtGap = 9.dp
private val CardArtCorner = 11.dp
private val BubbleShape = RoundedCornerShape(BubbleSize / 2)
private val SLEEP_MINUTES = listOf(15, 30, 45, 60)
private val LYRICS_INTERVAL = 200.milliseconds
private val CARD_TIME = 7.seconds
private val REST_TIME = 4.seconds
private const val REST_FADE_MILLIS = 500

/** The part of the width that counts as the side of the screen. */
private const val SIDE_PART = 0.12f

/** The part of the bubble that is out of sight while it hides. */
private const val HIDDEN_PART = 0.55f
