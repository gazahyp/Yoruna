package eu.kanade.presentation.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.autoscroll.AutoScroll
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.viewer.Viewer
import kotlinx.coroutines.delay
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Add
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Remove
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.glass.glassEdge
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val RESUME_AFTER_TOUCH_NANOS = 600_000_000L
private val ControlsVisibleTime = 2.5.seconds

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
    onStop: () -> Unit,
) {
    val density = LocalDensity.current.density
    val currentSpeed by rememberUpdatedState(speed)
    val currentPaused by rememberUpdatedState(paused)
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

/** Speed and stop buttons. They fade away while reading and come back with a touch. */
@Composable
fun AutoScrollControls(
    active: Boolean,
    speed: Int,
    onSpeedChange: (Int) -> Unit,
    onStop: () -> Unit,
    touchState: ReaderTouchState,
    modifier: Modifier = Modifier,
) {
    var recentlyTouched by remember { mutableStateOf(false) }
    LaunchedEffect(active, touchState.touches) {
        recentlyTouched = true
        delay(ControlsVisibleTime)
        recentlyTouched = false
    }

    AnimatedVisibility(
        visible = active && recentlyTouched,
        modifier = modifier,
        enter = fadeIn() + scaleIn(initialScale = 0.8f),
        exit = fadeOut() + scaleOut(targetScale = 0.8f),
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f))
                .glassEdge(CircleShape)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { onSpeedChange(speed - 1) },
                enabled = speed > AutoScroll.MIN_SPEED,
            ) {
                Icon(MaterialSymbols.Rounded.Remove, stringResource(MR.strings.auto_scroll_slower))
            }
            Text(
                text = speed.toString(),
                modifier = Modifier.widthIn(min = 28.dp),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            IconButton(
                onClick = { onSpeedChange(speed + 1) },
                enabled = speed < AutoScroll.MAX_SPEED,
            ) {
                Icon(MaterialSymbols.Rounded.Add, stringResource(MR.strings.auto_scroll_faster))
            }
            IconButton(onClick = onStop) {
                Icon(
                    MaterialSymbols.Rounded.Close,
                    stringResource(MR.strings.auto_scroll_stop),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
