package tachiyomi.presentation.core.components.glass

import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

/** The scenery that a theme draws behind its screens. */
enum class GlassScene {
    NIGHT,
    HALLOWEEN,
    SNOW,
    OCEAN,
    SAKURA,
    AURORA,
    SUNSET,
    GALAXY,
    FOREST,
    CHRISTMAS,
    LAVA,
    COFFEE,
}

val LocalGlassScene = staticCompositionLocalOf { GlassScene.NIGHT }

/** False when the user wants the scenery to stand still. */
val LocalGlassSceneMotion = staticCompositionLocalOf { true }

/** About 30 pictures per second is smooth for slow scenery and costs half the work of every frame. */
private const val FRAME_DELAY_MS = 30L

/** Background color, two soft glows and the scenery of the current theme. */
@Composable
fun GlassBackdrop(modifier: Modifier = Modifier) {
    val scene = LocalGlassScene.current
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val systemAllowsMotion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    val isMoving = LocalGlassSceneMotion.current && systemAllowsMotion
    var now by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    LaunchedEffect(isMoving) {
        while (isMoving) {
            withFrameNanos { now = SystemClock.uptimeMillis() }
            delay(FRAME_DELAY_MS)
        }
    }
    val painter = remember(scene, colors) { ScenePainter(scene, colors) }

    // Its own layer, so that a new picture of the scenery does not redraw the screen on top of it
    Spacer(
        modifier = modifier
            .graphicsLayer { clip = true }
            .glassBackdrop()
            .drawBehind {
                val seconds = if (isMoving) now / 1000f % LOOP_SECONDS else STILL_SECONDS
                with(painter) { draw(seconds) }
            },
    )
}

/** Keeps the float precise after the phone has been on for weeks. */
private const val LOOP_SECONDS = 7200f
private const val STILL_SECONDS = 37f
