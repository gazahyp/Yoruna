package eu.kanade.presentation.more

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.animatorDurationScale
import kotlinx.coroutines.delay
import tachiyomi.presentation.core.components.glass.LocalGlassSceneMotion
import kotlin.math.PI
import kotlin.math.sin

/** The logo in the colors of the theme, floating in a soft glow with a passing shine and twinkling stars. */
@Composable
fun YorunaLogo(size: Dp, modifier: Modifier = Modifier) {
    val glow = MaterialTheme.colorScheme.primary
    val accent = MaterialTheme.colorScheme.tertiary
    val star = remember { starPath() }
    // Only read while drawing, so the animation never recomposes or measures anything.
    var time by remember { mutableFloatStateOf(STILL_TIME) }
    val context = LocalContext.current
    val isMoving = LocalGlassSceneMotion.current && remember { context.animatorDurationScale > 0f }
    LaunchedEffect(isMoving) {
        time = STILL_TIME
        while (isMoving) {
            withFrameMillis { time = it % ROUND_MS / ROUND_MS.toFloat() }
            delay(FRAME_DELAY_MS)
        }
    }
    Image(
        painter = painterResource(R.drawable.ic_yoruna_logo),
        contentDescription = null,
        modifier = modifier
            .size(size)
            .drawBehind {
                drawGlow(glow, wave(time))
                STARS.forEach { (x, y, radius, phase) ->
                    drawStar(star, glow, Offset(x, y), radius, wave(time * 2 + phase))
                }
            }
            .graphicsLayer {
                translationY = (wave(time) - 0.5f) * -FLOAT.toPx()
                // Own layer, so the colors below only land on the logo itself.
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.linearGradient(
                        listOf(accent, glow),
                        Offset.Zero,
                        Offset(this.size.width, this.size.height),
                    ),
                    blendMode = BlendMode.SrcIn,
                )
                drawShine(time)
            },
    )
}

/** 0 to 1 and back once for every whole step of [time]. */
private fun wave(time: Float) = (sin(time * 2 * PI).toFloat() + 1) / 2

private fun DrawScope.drawGlow(color: Color, strength: Float) {
    val radius = size.minDimension * (0.68f + 0.1f * strength)
    drawCircle(
        brush = Brush.radialGradient(
            0f to color.copy(alpha = 0.22f + 0.2f * strength),
            0.5f to color.copy(alpha = 0.12f + 0.1f * strength),
            1f to Color.Transparent,
            radius = radius,
        ),
        radius = radius,
    )
}

/** A soft band of light that crosses the logo once per round, then stays away for a while. */
private fun DrawScope.drawShine(time: Float) {
    val width = size.width * 0.35f
    val x = size.width * (time * 3.5f - 0.5f)
    drawRect(
        brush = Brush.linearGradient(
            0f to Color.Transparent,
            0.5f to Color.White.copy(alpha = 0.75f),
            1f to Color.Transparent,
            start = Offset(x, 0f),
            end = Offset(x + width, width * 0.5f),
        ),
        blendMode = BlendMode.SrcAtop,
    )
}

private fun DrawScope.drawStar(path: Path, color: Color, at: Offset, radius: Float, strength: Float) {
    translate(size.width * at.x, size.height * at.y) {
        scale(size.minDimension * radius * (0.5f + 0.5f * strength), pivot = Offset.Zero) {
            drawPath(path, color, alpha = 0.15f + 0.85f * strength)
        }
    }
}

/** Four-pointed star with a radius of 1 around the origin. */
private fun starPath() = Path().apply {
    moveTo(0f, -1f)
    quadraticTo(0.12f, -0.12f, 1f, 0f)
    quadraticTo(0.12f, 0.12f, 0f, 1f)
    quadraticTo(-0.12f, 0.12f, -1f, 0f)
    quadraticTo(-0.12f, -0.12f, 0f, -1f)
    close()
}

/** Place and radius as a share of the logo, and where in its twinkle the star starts. */
private data class Star(val x: Float, val y: Float, val radius: Float, val phase: Float)

private val STARS = listOf(
    Star(0.78f, 0.14f, 0.1f, 0f),
    Star(0.95f, 0.3f, 0.055f, 0.4f),
    Star(0.05f, 0.24f, 0.065f, 0.7f),
)

private val FLOAT = 5.dp

private const val ROUND_MS = 5_000L

/** Where the logo rests when the user turned moving decorations off: no shine, all stars visible. */
private const val STILL_TIME = 0.9f

/** About 30 pictures per second, like the scenery behind it. */
private const val FRAME_DELAY_MS = 30L
