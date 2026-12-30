package eu.kanade.presentation.reader

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.SleepTimerChoices
import eu.kanade.presentation.components.rememberTimerClock
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.autoscroll.AutoScroll
import eu.kanade.tachiyomi.ui.reader.autoscroll.AutoScrollTimer
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.viewer.Viewer
import kotlinx.coroutines.delay
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Add
import mihon.icons.materialsymbols.rounded.Bedtime
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Remove
import mihon.icons.materialsymbols.roundedfilled.Pause
import mihon.icons.materialsymbols.roundedfilled.PlayArrow
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.glass.glassEdge
import tachiyomi.presentation.core.components.material.Slider
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val RESUME_AFTER_TOUCH_NANOS = 600_000_000L
private val ControlsVisibleTime = 3.seconds

// Choosing a time takes longer than a glance at the panel
private val ChoicesVisibleTime = 8.seconds
private val PanelShape = RoundedCornerShape(28.dp)

// Nobody is reading, or the next chapter never loads: let the screen turn off again
private val MaxTimeOnOneItem = 10.minutes

/** Knows when the user holds the page, so automatic reading doesn't pull it away. */
@Stable
class ReaderTouchState {
    private var isDown = false
    private var lastTouchNanos = 0L

    /** Goes up with every new touch. */
    var touches by mutableIntStateOf(0)
        private set

    fun onDown() {
        isDown = true
        touches++
    }

    fun onUp() {
        isDown = false
        lastTouchNanos = System.nanoTime()
    }

    fun isHolding(): Boolean = isDown || System.nanoTime() - lastTouchNanos < RESUME_AFTER_TOUCH_NANOS
}

/** Moves [viewer] forward while composed. */
@Composable
fun AutoScrollEffect(
    viewer: Viewer,
    speed: Int,
    paused: Boolean,
    touchState: ReaderTouchState,
    timer: AutoScrollTimer?,
    onTimerDue: () -> Unit,
    onStop: () -> Unit,
) {
    val density = LocalDensity.current.density
    val currentSpeed by rememberUpdatedState(speed)
    val currentPaused by rememberUpdatedState(paused)
    val currentTimer by rememberUpdatedState(timer)
    val currentOnTimerDue by rememberUpdatedState(onTimerDue)
    val currentOnStop by rememberUpdatedState(onStop)

    LaunchedEffect(viewer, density) {
        val motion = AutoScroll.StripMotion(density)
        var previousFrame = withFrameNanos { it }
        var item = viewer.activeItem
        var timeOnItem = 0L
        while (true) {
            val elapsed = withFrameNanos { now ->
                AutoScroll.frameNanos(previousFrame, now).also { previousFrame = now }
            }
            if (currentTimer?.isDue(viewer.activeItem, SystemClock.elapsedRealtime()) == true) {
                currentOnTimerDue()
                break
            }
            if (currentPaused) continue
            if (viewer.activeItem !== item) {
                item = viewer.activeItem
                timeOnItem = 0
            }
            if (touchState.isHolding()) {
                timeOnItem = 0
                continue
            }
            timeOnItem += elapsed
            if (viewer.isAtEnd || timeOnItem > MaxTimeOnOneItem.inWholeNanoseconds) {
                currentOnStop()
                break
            }
            if (viewer.isStrip) {
                if (item.isLoading()) continue
                val pixels = motion.advance(elapsed, currentSpeed)
                if (pixels > 0) viewer.autoAdvance(pixels)
            } else {
                // The time to read a page starts when it can be seen
                if (item.isLoading()) {
                    timeOnItem = 0
                } else if (timeOnItem >= AutoScroll.pageDurationNanos(currentSpeed)) {
                    timeOnItem = 0
                    viewer.autoAdvance(0)
                }
            }
        }
    }
}

private fun Any?.isLoading(): Boolean {
    return this is ReaderPage && status != Page.State.Ready && status !is Page.State.Error
}

/**
 * Panel to pause, stop and set the speed. It fades away while reading, comes back with a touch and stays while paused.
 *
 * @param isStrip true when the pages are one long strip, false when they are turned one by one.
 */
@Composable
fun AutoScrollControls(
    active: Boolean,
    paused: Boolean,
    isStrip: Boolean,
    speed: Int,
    onTogglePause: () -> Unit,
    onSpeedChange: (Int) -> Unit,
    onStop: () -> Unit,
    timer: AutoScrollTimer?,
    onTimerSelect: (Int?) -> Unit,
    onTimerCancel: () -> Unit,
    touchState: ReaderTouchState,
    modifier: Modifier = Modifier,
) {
    var recentlyTouched by remember { mutableStateOf(false) }
    var showsTimer by remember { mutableStateOf(false) }
    LaunchedEffect(active, paused, touchState.touches, showsTimer) {
        recentlyTouched = true
        // A finger that still drags the slider keeps the panel open
        do {
            delay(if (showsTimer) ChoicesVisibleTime else ControlsVisibleTime)
        } while (touchState.isHolding())
        recentlyTouched = false
    }
    val isVisible = active && (paused || recentlyTouched)
    LaunchedEffect(isVisible) {
        if (!isVisible) showsTimer = false
    }

    AnimatedVisibility(
        visible = isVisible,
        modifier = modifier,
        enter = fadeIn() + slideInVertically { it / 3 },
        exit = fadeOut() + slideOutVertically { it / 3 },
    ) {
        AutoScrollPanel(
            paused = paused,
            isStrip = isStrip,
            speed = speed,
            onTogglePause = onTogglePause,
            onSpeedChange = onSpeedChange,
            onStop = onStop,
            showsTimer = showsTimer,
            onShowsTimerChange = { showsTimer = it },
            timer = timer,
            onTimerSelect = onTimerSelect,
            onTimerCancel = onTimerCancel,
        )
    }
}

@Composable
private fun AutoScrollPanel(
    paused: Boolean,
    isStrip: Boolean,
    speed: Int,
    onTogglePause: () -> Unit,
    onSpeedChange: (Int) -> Unit,
    onStop: () -> Unit,
    showsTimer: Boolean,
    onShowsTimerChange: (Boolean) -> Unit,
    timer: AutoScrollTimer?,
    onTimerSelect: (Int?) -> Unit,
    onTimerCancel: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .widthIn(max = 340.dp)
            .fillMaxWidth()
            .clip(PanelShape)
            .background(colors.surfaceContainerHigh.copy(alpha = 0.94f))
            .glassEdge(PanelShape)
            // Touches between the buttons must not turn the page below
            .pointerInput(Unit) { detectTapGestures {} }
            .padding(start = 12.dp, top = 12.dp, end = 8.dp, bottom = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledIconButton(onClick = onTogglePause, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = if (paused) {
                        MaterialSymbols.RoundedFilled.PlayArrow
                    } else {
                        MaterialSymbols.RoundedFilled.Pause
                    },
                    contentDescription = stringResource(
                        if (paused) MR.strings.auto_scroll_resume else MR.strings.auto_scroll_pause,
                    ),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = stringResource(
                        if (paused) MR.strings.auto_scroll_paused else MR.strings.action_auto_scroll,
                    ),
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isStrip) {
                        stringResource(paceName(AutoScroll.paceOf(speed)))
                    } else {
                        stringResource(MR.strings.auto_scroll_seconds_per_page, AutoScroll.pageSeconds(speed))
                    },
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconToggleButton(checked = showsTimer, onCheckedChange = onShowsTimerChange) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Bedtime,
                    contentDescription = stringResource(MR.strings.music_sleep),
                    tint = if (showsTimer || timer != null) colors.primary else colors.onSurfaceVariant,
                )
            }
            IconButton(onClick = onStop) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Close,
                    contentDescription = stringResource(MR.strings.auto_scroll_stop),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { onSpeedChange(speed - 1) },
                enabled = speed > AutoScroll.MIN_SPEED,
            ) {
                Icon(MaterialSymbols.Rounded.Remove, stringResource(MR.strings.auto_scroll_slower))
            }
            Slider(
                value = speed,
                onValueChange = onSpeedChange,
                modifier = Modifier.weight(1f),
                valueRange = AutoScroll.MIN_SPEED..AutoScroll.MAX_SPEED,
            )
            IconButton(
                onClick = { onSpeedChange(speed + 1) },
                enabled = speed < AutoScroll.MAX_SPEED,
            ) {
                Icon(MaterialSymbols.Rounded.Add, stringResource(MR.strings.auto_scroll_faster))
            }
        }
        if (showsTimer) TimerChoices(timer, onTimerSelect, onTimerCancel)
    }
}

@Composable
private fun TimerChoices(timer: AutoScrollTimer?, onSelect: (Int?) -> Unit, onCancel: () -> Unit) {
    val now by rememberTimerClock(timer)
    SleepTimerChoices(
        label = when (timer) {
            null -> stringResource(MR.strings.auto_scroll_sleep_info)
            is AutoScrollTimer.After -> stringResource(MR.strings.music_sleep_left, timer.minutesLeft(now))
            is AutoScrollTimer.EndOfChapter -> stringResource(MR.strings.auto_scroll_sleep_after_chapter)
        },
        minutes = AutoScrollTimer.MINUTES,
        endText = stringResource(MR.strings.auto_scroll_sleep_chapter),
        isSelected = { minutes ->
            when (timer) {
                null -> false
                is AutoScrollTimer.After -> timer.minutes == minutes
                is AutoScrollTimer.EndOfChapter -> minutes == null
            }
        },
        onSelect = onSelect,
        onCancel = onCancel,
        modifier = Modifier.padding(start = 4.dp, end = 8.dp, bottom = 8.dp),
    )
}

private fun paceName(pace: AutoScroll.Pace) = when (pace) {
    AutoScroll.Pace.RELAXED -> MR.strings.auto_scroll_pace_relaxed
    AutoScroll.Pace.NORMAL -> MR.strings.auto_scroll_pace_normal
    AutoScroll.Pace.FAST -> MR.strings.auto_scroll_pace_fast
    AutoScroll.Pace.VERY_FAST -> MR.strings.auto_scroll_pace_very_fast
}
