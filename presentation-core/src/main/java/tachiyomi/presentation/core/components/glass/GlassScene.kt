package tachiyomi.presentation.core.components.glass

import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.ColorScheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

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
private const val TAU = (2 * PI).toFloat()

/** Repeatable pseudo random number from 0 to 1. */
private fun random(index: Int, salt: Int): Float {
    val value = sin(index * 127.1f + salt * 311.7f) * 43758.547f
    return value - floor(value)
}

private fun fraction(value: Float) = value - floor(value)

private class ScenePainter(private val scene: GlassScene, private val colors: ColorScheme) {

    private val isDark = colors.background.luminance() < 0.5f
    private val primary = colors.primary
    private val secondary = colors.secondary
    private val tertiary = colors.tertiary

    /** Snow and stars are white, but have to be tinted on a light background. */
    private val bright = if (isDark) Color.White else colors.primary
    private val strength = if (isDark) 1f else 0.6f
    private val path = Path()
    private val cut = Path()

    fun DrawScope.draw(time: Float) {
        // One unit is a dp on a phone of 360 dp, so the small preview shows the same picture
        val unit = min(size.width, size.height) / 360f
        when (scene) {
            GlassScene.NIGHT -> {
                stars(time, unit, 46)
                crescent(unit, primary)
                shootingStar(time, unit)
            }
            GlassScene.HALLOWEEN -> {
                stars(time, unit, 18)
                fullMoon(unit, primary)
                hills(unit, 0.10f, tertiary, 0.10f, 0.7f)
                pumpkin(time, unit, Offset(size.width * 0.16f, size.height * 0.845f), 24f)
                pumpkin(time + 3f, unit, Offset(size.width * 0.31f, size.height * 0.86f), 15f)
                pumpkin(time + 7f, unit, Offset(size.width * 0.84f, size.height * 0.85f), 19f)
                bats(time, unit)
            }
            GlassScene.SNOW -> {
                hills(unit, 0.16f, primary, 0.10f, 0f)
                hills(unit, 0.10f, bright, 0.12f, 2.4f)
                snow(time, unit, 54, crystals = 9)
            }
            GlassScene.OCEAN -> {
                lightRays(time)
                fish(time, unit)
                bubbles(time, unit)
                waves(time, unit, listOf(primary, secondary, primary), 0.24f)
            }
            GlassScene.SAKURA -> {
                branch(unit)
                petals(time, unit)
            }
            GlassScene.AURORA -> {
                stars(time, unit, 34)
                aurora(time)
                mountains(0.20f, secondary, 0.10f, 3)
                mountains(0.13f, primary, 0.10f, 11)
            }
            GlassScene.SUNSET -> {
                sun(time, unit)
                birds(time, unit)
                hills(unit, 0.17f, tertiary, 0.14f, 1.2f)
                hills(unit, 0.10f, primary, 0.14f, 4.1f)
            }
            GlassScene.GALAXY -> {
                nebula(time)
                stars(time, unit, 70)
                planet(time, unit)
                shootingStar(time, unit)
            }
            GlassScene.FOREST -> {
                pines(unit, 0.22f, tertiary, 0.08f, 5)
                pines(unit, 0.15f, primary, 0.12f, 9)
                fireflies(time, unit)
            }
            GlassScene.CHRISTMAS -> {
                pines(unit, 0.17f, secondary, 0.13f, 7)
                stringLights(time, unit)
                snow(time, unit, 34, crystals = 5)
            }
            GlassScene.LAVA -> {
                waves(time * 0.5f, unit, listOf(secondary, primary, tertiary), 0.18f)
                embers(time, unit)
            }
            GlassScene.COFFEE -> {
                beans(time, unit)
                steam(time, unit)
            }
        }
    }

    private fun DrawScope.stars(time: Float, unit: Float, count: Int) {
        repeat(count) { i ->
            val twinkle = 0.55f + 0.45f * sin(time * (0.6f + random(i, 3)) + random(i, 4) * TAU)
            drawCircle(
                color = bright,
                radius = (0.6f + 1.2f * random(i, 2)) * unit,
                center = Offset(random(i, 0) * size.width, random(i, 1) * size.height * 0.92f),
                alpha = 0.5f * twinkle * strength,
            )
        }
    }

    private fun DrawScope.shootingStar(time: Float, unit: Float) {
        val round = floor(time / 9f).toInt()
        val progress = time % 9f / 0.9f
        if (progress >= 1f) return
        val start = Offset(size.width * (0.3f + 0.7f * random(round, 5)), size.height * 0.35f * random(round, 6))
        val head = start + Offset(-170f * unit * progress, 95f * unit * progress)
        val tail = head + Offset(62f * unit, -34f * unit)
        drawLine(
            brush = Brush.linearGradient(listOf(bright, Color.Transparent), head, tail),
            start = head,
            end = tail,
            strokeWidth = 1.6f * unit,
            cap = StrokeCap.Round,
            alpha = sin(progress * PI.toFloat()) * 0.8f * strength,
        )
    }

    private fun DrawScope.crescent(unit: Float, color: Color) {
        val center = Offset(size.width - 62f * unit, size.height * 0.17f)
        val radius = 27f * unit
        glow(center, radius * 3f, color, 0.16f)
        path.reset()
        path.addOval(circleBounds(center, radius))
        cut.reset()
        cut.addOval(circleBounds(center + Offset(-13f * unit, -8f * unit), radius * 0.92f))
        path.op(path, cut, PathOperation.Difference)
        drawPath(path, color, alpha = 0.34f * strength)
    }

    private fun DrawScope.fullMoon(unit: Float, color: Color) {
        val center = Offset(size.width * 0.78f, size.height * 0.19f)
        glow(center, 130f * unit, color, 0.30f)
        drawCircle(color, 44f * unit, center, alpha = 0.32f * strength)
        drawCircle(colors.background, 8f * unit, center + Offset(-14f * unit, -9f * unit), alpha = 0.16f)
        drawCircle(colors.background, 5f * unit, center + Offset(13f * unit, 14f * unit), alpha = 0.16f)
        drawCircle(colors.background, 6f * unit, center + Offset(17f * unit, -14f * unit), alpha = 0.13f)
    }

    private fun DrawScope.glow(center: Offset, radius: Float, color: Color, alpha: Float) {
        drawCircle(
            brush = Brush.radialGradient(
                listOf(color.copy(alpha = alpha * strength), Color.Transparent),
                center,
                radius.coerceAtLeast(1f),
            ),
            radius = radius,
            center = center,
        )
    }

    private fun DrawScope.bats(time: Float, unit: Float) {
        repeat(7) { i ->
            val scale = (7f + 9f * random(i, 1)) * unit
            val travel = fraction(time * (0.018f + 0.02f * random(i, 2)) + random(i, 3))
            val x = -40f * unit + travel * (size.width + 80f * unit)
            val y = size.height * (0.12f + 0.55f * random(i, 4)) + sin(time * 1.1f + i) * 14f * unit
            val flap = sin(time * (7f + 3f * random(i, 5)) + i)
            translate(if (i % 2 == 0) x else size.width - x, y) { bat(scale, flap) }
        }
    }

    private fun DrawScope.bat(scale: Float, flap: Float) {
        val tip = -scale * 0.75f * flap
        path.reset()
        path.moveTo(0f, -scale * 0.35f)
        for (side in intArrayOf(1, -1)) {
            path.moveTo(0f, -scale * 0.3f)
            path.quadraticTo(side * scale * 0.7f, -scale * 0.5f + tip * 0.6f, side * scale * 1.6f, tip)
            path.quadraticTo(side * scale * 1.25f, scale * 0.15f + tip * 0.6f, side * scale, scale * 0.3f + tip * 0.3f)
            path.quadraticTo(side * scale * 0.75f, scale * 0.02f, side * scale * 0.5f, scale * 0.35f)
            path.quadraticTo(side * scale * 0.25f, scale * 0.1f, 0f, scale * 0.55f)
            path.close()
        }
        path.moveTo(-scale * 0.2f, -scale * 0.3f)
        path.lineTo(-scale * 0.17f, -scale * 0.62f)
        path.lineTo(0f, -scale * 0.38f)
        path.lineTo(scale * 0.17f, -scale * 0.62f)
        path.lineTo(scale * 0.2f, -scale * 0.3f)
        path.close()
        drawPath(path, secondary, alpha = 0.42f * strength)
    }

    private fun DrawScope.pumpkin(time: Float, unit: Float, center: Offset, radius: Float) {
        val r = radius * unit
        val flicker = 0.75f + 0.25f * sin(time * 5f) * sin(time * 1.7f)
        glow(center, r * 2.6f, primary, 0.22f * flicker)
        for (offset in floatArrayOf(-0.5f, 0.5f, 0f)) {
            drawOval(
                color = primary,
                topLeft = center + Offset((offset - 0.55f) * r, -r * 0.75f),
                size = Size(r * 1.1f, r * 1.5f),
                alpha = 0.20f * strength,
            )
        }
        drawLine(
            tertiary,
            center + Offset(0f, -r * 0.7f),
            center + Offset(r * 0.18f, -r * 1.1f),
            3f * unit,
            alpha = 0.4f,
        )
        path.reset()
        for (side in floatArrayOf(-0.42f, 0.42f)) {
            path.moveTo(center.x + side * r, center.y - r * 0.35f)
            path.lineTo(center.x + (side - 0.2f) * r, center.y)
            path.lineTo(center.x + (side + 0.2f) * r, center.y)
            path.close()
        }
        path.moveTo(center.x - r * 0.62f, center.y + r * 0.2f)
        path.quadraticTo(center.x, center.y + r * 0.78f, center.x + r * 0.62f, center.y + r * 0.2f)
        path.quadraticTo(center.x, center.y + r * 0.42f, center.x - r * 0.62f, center.y + r * 0.2f)
        path.close()
        drawPath(path, colors.secondaryContainer, alpha = 0.35f + 0.35f * flicker)
    }

    private fun DrawScope.snow(time: Float, unit: Float, count: Int, crystals: Int) {
        repeat(count) { i ->
            val depth = 0.35f + 0.65f * random(i, 1)
            val y = fraction(random(i, 2) + time * 0.030f * depth) * (size.height + 20f * unit) - 10f * unit
            val x = random(i, 3) * size.width + sin(time * 0.7f * depth + i) * 12f * unit
            if (i < crystals) {
                crystal(Offset(x, y), (5f + 6f * depth) * unit, time * 12f * (depth - 0.6f) + i * 20f, unit)
            } else {
                drawCircle(bright, 2.3f * depth * unit, Offset(x, y), alpha = 0.5f * depth * strength)
            }
        }
    }

    private fun DrawScope.crystal(center: Offset, radius: Float, angle: Float, unit: Float) {
        repeat(6) { arm ->
            rotate(angle + arm * 60f, center) {
                val top = center + Offset(0f, -radius)
                drawLine(bright, center, top, unit, StrokeCap.Round, alpha = 0.45f * strength)
                val knot = center + Offset(0f, -radius * 0.58f)
                val twig = Offset(radius * 0.26f, -radius * 0.24f)
                drawLine(bright, knot, knot + twig, unit, StrokeCap.Round, alpha = 0.45f * strength)
                drawLine(bright, knot, knot + Offset(-twig.x, twig.y), unit, StrokeCap.Round, alpha = 0.45f * strength)
            }
        }
    }

    private fun DrawScope.hills(unit: Float, height: Float, color: Color, alpha: Float, phase: Float) {
        val top = size.height * (1f - height)
        path.reset()
        path.moveTo(0f, size.height)
        for (step in 0..12) {
            val x = size.width * step / 12f
            path.lineTo(x, top + sin(step / 12f * TAU * 0.8f + phase) * 20f * unit)
        }
        path.lineTo(size.width, size.height)
        path.close()
        drawPath(path, color, alpha = alpha * strength)
    }

    private fun DrawScope.mountains(height: Float, color: Color, alpha: Float, seed: Int) {
        val base = size.height * (1f - height)
        path.reset()
        path.moveTo(0f, size.height)
        for (step in 0..8) {
            val peak = if (step % 2 == 0) 0.02f else -0.05f - 0.05f * random(step, seed)
            path.lineTo(size.width * step / 8f, base + peak * size.height)
        }
        path.lineTo(size.width, size.height)
        path.close()
        drawPath(path, color, alpha = alpha * strength)
    }

    private fun DrawScope.waves(time: Float, unit: Float, tints: List<Color>, height: Float) {
        tints.forEachIndexed { layer, color ->
            val top = size.height * (1f - height + layer * height * 0.28f)
            path.reset()
            path.moveTo(0f, size.height)
            for (step in 0..24) {
                val x = step / 24f
                val swell = sin(x * TAU * (1.1f + layer * 0.3f) + time * (0.5f + layer * 0.16f) + layer * 2f)
                val ripple = sin(x * TAU * 2.7f - time * 0.7f + layer)
                path.lineTo(x * size.width, top + (swell * 11f + ripple * 3f) * unit)
            }
            path.lineTo(size.width, size.height)
            path.close()
            drawPath(path, color, alpha = 0.10f * strength)
        }
    }

    private fun DrawScope.lightRays(time: Float) {
        repeat(4) { i ->
            val x = size.width * (0.1f + 0.27f * i) + sin(time * 0.22f + i * 1.7f) * size.width * 0.06f
            val end = size.height * 0.62f
            path.reset()
            path.moveTo(x, 0f)
            path.lineTo(x + size.width * 0.09f, 0f)
            path.lineTo(x - size.width * 0.02f, end)
            path.lineTo(x - size.width * 0.26f, end)
            path.close()
            val alpha = (0.10f + 0.05f * sin(time * 0.5f + i * 2f)) * strength
            drawPath(path, Brush.verticalGradient(listOf(primary.copy(alpha = alpha), Color.Transparent), 0f, end))
        }
    }

    private fun DrawScope.bubbles(time: Float, unit: Float) {
        repeat(20) { i ->
            val radius = (2f + 6f * random(i, 1)) * unit
            val rise = fraction(random(i, 2) + time * (0.022f + 0.025f * random(i, 3)))
            val x = random(i, 4) * size.width + sin(time * 1.2f + i) * 6f * unit
            val center = Offset(x, size.height * (1f - rise))
            val alpha = 0.42f * min(1f, (1f - rise) * 4f) * strength
            drawCircle(bright, radius, center, alpha = alpha * 0.16f)
            drawCircle(bright, radius, center, alpha = alpha, style = Stroke(0.9f * unit))
            drawCircle(bright, radius * 0.2f, center + Offset(-radius * 0.38f, -radius * 0.38f), alpha = alpha)
        }
    }

    private fun DrawScope.fish(time: Float, unit: Float) {
        repeat(5) { i ->
            val length = (13f + 12f * random(i, 1)) * unit
            val travel = fraction(random(i, 2) + time * (0.012f + 0.012f * random(i, 3)))
            val side = if (i % 2 == 0) 1f else -1f
            val x = -30f * unit + travel * (size.width + 60f * unit)
            val y = size.height * (0.3f + 0.45f * random(i, 4)) + sin(time * 0.8f + i) * 8f * unit
            val tail = sin(time * 6f + i) * length * 0.12f
            translate(if (side > 0) x else size.width - x, y) {
                path.reset()
                path.moveTo(side * length * 0.5f, 0f)
                path.quadraticTo(0f, -length * 0.36f, -side * length * 0.42f, 0f)
                path.lineTo(-side * length * 0.72f, -length * 0.22f + tail)
                path.lineTo(-side * length * 0.66f, length * 0.22f + tail)
                path.lineTo(-side * length * 0.42f, 0f)
                path.quadraticTo(0f, length * 0.36f, side * length * 0.5f, 0f)
                path.close()
                drawPath(path, if (i % 3 == 0) tertiary else secondary, alpha = 0.26f * strength)
            }
        }
    }

    private fun DrawScope.branch(unit: Float) {
        val end = Offset(size.width * 0.52f, size.height * 0.15f)
        path.reset()
        path.moveTo(size.width, size.height * 0.05f)
        path.quadraticTo(size.width * 0.78f, size.height * 0.07f, end.x, end.y)
        path.moveTo(size.width * 0.8f, size.height * 0.078f)
        path.quadraticTo(size.width * 0.76f, size.height * 0.13f, size.width * 0.78f, size.height * 0.2f)
        drawPath(path, secondary, alpha = 0.30f * strength, style = Stroke(3f * unit, cap = StrokeCap.Round))
        val spots = floatArrayOf(0.53f, 0.148f, 0.63f, 0.12f, 0.72f, 0.083f, 0.78f, 0.195f, 0.77f, 0.14f, 0.88f, 0.07f)
        for (i in 0 until spots.size / 2) {
            val center = Offset(size.width * spots[i * 2], size.height * spots[i * 2 + 1])
            val radius = (8f + 4f * random(i, 8)) * unit
            repeat(5) { petal ->
                rotate(petal * 72f + i * 17f, center) {
                    drawOval(
                        primary,
                        center + Offset(-radius * 0.32f, -radius),
                        Size(radius * 0.64f, radius),
                        alpha = 0.36f * strength,
                    )
                }
            }
            drawCircle(tertiary, radius * 0.2f, center, alpha = 0.6f * strength)
        }
    }

    private fun DrawScope.petals(time: Float, unit: Float) {
        repeat(26) { i ->
            val depth = 0.45f + 0.55f * random(i, 1)
            val fall = fraction(random(i, 2) + time * 0.026f * depth)
            val x = fraction(random(i, 3) - time * 0.010f * depth) * size.width + sin(time * 0.8f + i) * 18f * unit
            val center = Offset(x, fall * (size.height + 30f * unit) - 15f * unit)
            val length = 10f * depth * unit
            // The petal tumbles: it gets narrow and wide again
            val width = length * (0.25f + 0.45f * abs(sin(time * 0.9f + i)))
            rotate(time * 26f * (random(i, 4) - 0.5f) + i * 40f, center) {
                path.reset()
                path.moveTo(center.x, center.y - length)
                path.quadraticTo(center.x + width * 1.6f, center.y - length * 0.2f, center.x, center.y + length)
                path.quadraticTo(center.x - width * 1.6f, center.y - length * 0.2f, center.x, center.y - length)
                path.close()
                drawPath(path, if (i % 4 == 0) secondary else primary, alpha = 0.50f * depth * strength)
            }
        }
    }

    private fun DrawScope.aurora(time: Float) {
        val tints = listOf(primary, secondary, tertiary)
        tints.forEachIndexed { layer, color ->
            val height = size.height * (0.30f + layer * 0.05f)
            repeat(26) { i ->
                val x = i / 25f
                val top = size.height * (0.05f + layer * 0.05f) +
                    sin(x * TAU * 0.9f + time * 0.24f + layer * 1.9f) * size.height * 0.045f
                val shine = 0.5f + 0.5f * sin(x * TAU * 1.6f - time * 0.4f + layer * 2.2f)
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.Transparent, color.copy(alpha = 0.19f * shine * strength), Color.Transparent),
                        top,
                        top + height,
                    ),
                    topLeft = Offset(x * size.width - size.width * 0.03f, top),
                    size = Size(size.width * 0.06f, height),
                )
            }
        }
    }

    private fun DrawScope.sun(time: Float, unit: Float) {
        val center = Offset(size.width * 0.5f, size.height * 0.76f)
        val radius = 92f * unit
        glow(center, radius * (2.5f + 0.08f * sin(time * 0.6f)), secondary, 0.30f)
        // Stripes that get thinner toward the top, as in an old poster
        val stripes = 7
        repeat(stripes) { i ->
            val top = center.y - radius + 2f * radius * i / stripes
            val gap = radius * 0.035f * i
            path.reset()
            path.addOval(circleBounds(center, radius))
            cut.reset()
            cut.addRect(
                Rect(
                    center.x - radius,
                    top + gap,
                    center.x + radius,
                    top + 2f * radius / stripes,
                ),
            )
            path.op(path, cut, PathOperation.Intersect)
            drawPath(
                path,
                Brush.verticalGradient(listOf(secondary, primary, tertiary), center.y - radius, center.y + radius),
                alpha = 0.26f * strength,
            )
        }
    }

    private fun DrawScope.birds(time: Float, unit: Float) {
        repeat(6) { i ->
            val travel = fraction(0.16f * random(i, 1) + time * 0.012f)
            val center = Offset(
                travel * (size.width + 80f * unit) - 40f * unit + i * 13f * unit,
                size.height * 0.30f + (i % 3) * 13f * unit + sin(time * 0.7f + i) * 5f * unit,
            )
            val wing = (6f + 3f * random(i, 2)) * unit
            val lift = wing * (0.35f + 0.35f * sin(time * 4f + i * 1.3f))
            path.reset()
            path.moveTo(center.x - wing, center.y - lift)
            path.quadraticTo(center.x - wing * 0.4f, center.y - lift, center.x, center.y)
            path.quadraticTo(center.x + wing * 0.4f, center.y - lift, center.x + wing, center.y - lift)
            drawPath(path, primary, alpha = 0.5f * strength, style = Stroke(1.4f * unit, cap = StrokeCap.Round))
        }
    }

    private fun DrawScope.nebula(time: Float) {
        val drift = sin(time * 0.1f) * size.width * 0.05f
        glow(Offset(size.width * 0.25f + drift, size.height * 0.34f), size.width * 0.65f, tertiary, 0.20f)
        glow(Offset(size.width * 0.75f - drift, size.height * 0.56f), size.width * 0.6f, secondary, 0.18f)
        glow(Offset(size.width * 0.4f, size.height * 0.8f + drift), size.width * 0.6f, primary, 0.16f)
    }

    private fun DrawScope.planet(time: Float, unit: Float) {
        val center = Offset(size.width * 0.80f, size.height * 0.20f + sin(time * 0.4f) * 4f * unit)
        val radius = 30f * unit
        val ring = Size(radius * 3.7f, radius * 0.95f)
        val corner = center - Offset(ring.width / 2, ring.height / 2)
        glow(center, radius * 2.6f, primary, 0.22f)
        rotate(-20f, center) {
            drawArc(secondary, 180f, 180f, false, corner, ring, alpha = 0.36f * strength, style = Stroke(3.4f * unit))
        }
        drawCircle(
            Brush.linearGradient(
                listOf(tertiary, primary, colors.primaryContainer),
                center - Offset(radius, radius),
                center + Offset(radius, radius),
            ),
            radius,
            center,
            alpha = 0.55f * strength,
        )
        rotate(-20f, center) {
            drawArc(secondary, 0f, 180f, false, corner, ring, alpha = 0.50f * strength, style = Stroke(3.4f * unit))
        }
    }

    private fun DrawScope.pines(unit: Float, height: Float, color: Color, alpha: Float, count: Int) {
        val base = size.height * (1f - height * 0.35f)
        path.reset()
        repeat(count) { i ->
            val x = size.width * (i + 0.5f) / count + (random(i, count) - 0.5f) * 20f * unit
            val tree = size.height * height * (0.62f + 0.38f * random(i, count + 1))
            repeat(3) { tier ->
                val top = base - tree * (1f - tier * 0.24f)
                val half = tree * (0.15f + tier * 0.07f)
                path.moveTo(x, top)
                path.lineTo(x + half, top + tree * 0.42f)
                path.lineTo(x - half, top + tree * 0.42f)
                path.close()
            }
        }
        path.addRect(
            Rect(0f, base - size.height * height * 0.1f, size.width, size.height),
        )
        drawPath(path, color, alpha = alpha * strength)
    }

    private fun DrawScope.fireflies(time: Float, unit: Float) {
        repeat(22) { i ->
            val center = Offset(
                random(i, 1) * size.width + sin(time * (0.3f + 0.3f * random(i, 2)) + i) * 26f * unit,
                size.height * (0.25f + 0.65f * random(i, 3)) +
                    cos(time * (0.25f + 0.3f * random(i, 4)) + i) * 20f * unit,
            )
            val pulse = 0.5f + 0.5f * sin(time * (1f + random(i, 5)) + i * 2f)
            glow(center, 11f * unit, secondary, 0.45f * pulse)
            drawCircle(secondary, 1.7f * unit, center, alpha = (0.25f + 0.65f * pulse) * strength)
        }
    }

    private fun DrawScope.stringLights(time: Float, unit: Float) {
        val tints = listOf(primary, tertiary, secondary)
        val y = size.height * 0.125f
        val sag = 30f * unit
        val spans = 3
        repeat(spans) { span ->
            val left = size.width * span / spans
            val right = size.width * (span + 1) / spans
            path.reset()
            path.moveTo(left, y)
            path.quadraticTo((left + right) / 2, y + sag * 2, right, y)
            drawPath(path, secondary, alpha = 0.35f * strength, style = Stroke(1.2f * unit))
            repeat(5) { bulb ->
                val t = (bulb + 0.5f) / 5f
                val center = Offset(left + (right - left) * t, y + 4f * sag * t * (1f - t) + 6f * unit)
                val index = span * 5 + bulb
                val on = 0.5f + 0.5f * sin(time * 1.6f + index * 2.1f)
                val color = tints[index % tints.size]
                glow(center, 16f * unit, color, 0.55f * on)
                drawCircle(color, 3.4f * unit, center, alpha = (0.35f + 0.6f * on) * strength)
            }
        }
    }

    private fun DrawScope.embers(time: Float, unit: Float) {
        repeat(38) { i ->
            val rise = fraction(random(i, 1) + time * (0.03f + 0.05f * random(i, 2)))
            val center = Offset(
                random(i, 3) * size.width + sin(time * 1.4f + i) * 14f * unit * rise,
                size.height * (1f - rise),
            )
            val heat = (1f - rise) * (0.6f + 0.4f * sin(time * 6f + i))
            if (i % 4 == 0) glow(center, 9f * unit, primary, 0.5f * heat)
            drawCircle(
                if (i % 2 == 0) primary else secondary,
                (1f + 1.7f * random(i, 4)) * unit,
                center,
                alpha = heat.coerceIn(0f, 1f) * 0.85f * strength,
            )
        }
    }

    private fun DrawScope.beans(time: Float, unit: Float) {
        repeat(13) { i ->
            val center = Offset(
                random(i, 1) * size.width,
                size.height * random(i, 2) + sin(time * 0.35f + i) * 9f * unit,
            )
            val length = (9f + 7f * random(i, 3)) * unit
            rotate(random(i, 4) * 360f + time * 3f * (random(i, 5) - 0.5f), center) {
                drawOval(
                    primary,
                    center - Offset(length * 0.62f, length),
                    Size(length * 1.24f, length * 2f),
                    alpha = 0.15f * strength,
                )
                path.reset()
                path.moveTo(center.x, center.y - length * 0.85f)
                path.cubicTo(
                    center.x + length * 0.5f,
                    center.y - length * 0.3f,
                    center.x - length * 0.5f,
                    center.y + length * 0.3f,
                    center.x,
                    center.y + length * 0.85f,
                )
                drawPath(path, colors.background, alpha = 0.6f, style = Stroke(1.6f * unit, cap = StrokeCap.Round))
            }
        }
    }

    private fun DrawScope.steam(time: Float, unit: Float) {
        repeat(4) { i ->
            val x = size.width * (0.2f + 0.2f * i)
            val bottom = size.height * 0.96f
            val height = size.height * (0.42f + 0.1f * random(i, 6))
            path.reset()
            for (step in 0..20) {
                val t = step / 20f
                val sway = sin(t * TAU * 1.2f - time * 0.7f + i * 1.6f) * (6f + 22f * t) * unit
                if (step == 0) path.moveTo(x + sway, bottom) else path.lineTo(x + sway, bottom - height * t)
            }
            drawPath(
                path,
                Brush.verticalGradient(
                    listOf(Color.Transparent, bright.copy(alpha = 0.13f * strength), Color.Transparent),
                    bottom - height,
                    bottom,
                ),
                style = Stroke(12f * unit, cap = StrokeCap.Round),
            )
        }
    }

    private fun circleBounds(center: Offset, radius: Float) = Rect(center, radius)
}
