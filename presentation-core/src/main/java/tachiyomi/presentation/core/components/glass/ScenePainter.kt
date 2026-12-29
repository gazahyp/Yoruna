package tachiyomi.presentation.core.components.glass

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

private const val TAU = (2 * PI).toFloat()

/** The radius that a glow is made for. Every other size is a scaled copy of it. */
private const val GLOW_RADIUS = 100f

/** Repeatable pseudo random number from 0 to 1. */
private fun random(index: Int, salt: Int): Float {
    val value = sin(index * 127.1f + salt * 311.7f) * 43758.547f
    return value - floor(value)
}

private fun fraction(value: Float) = value - floor(value)

/**
 * Draws the scenery of a theme. Everything that stands still is made once for a screen size and kept, so a picture
 * only costs the few things that move.
 */
internal class ScenePainter(private val scene: GlassScene, private val colors: ColorScheme) {

    private val isDark = colors.background.luminance() < 0.5f
    private val primary = colors.primary
    private val secondary = colors.secondary
    private val tertiary = colors.tertiary

    /** Snow and stars are white, but have to be tinted on a light background. */
    private val bright = if (isDark) Color.White else colors.primary
    private val strength = if (isDark) 1f else 0.6f
    private val path = Path()

    private var keptSize = Size.Unspecified
    private val shapes = HashMap<Int, Path>()
    private val fills = HashMap<Int, Brush>()
    private val glows = HashMap<Color, Brush>()

    private inline fun shape(key: Int, build: Path.() -> Unit): Path = shapes.getOrPut(key) { Path().apply(build) }

    private inline fun fill(key: Int, build: () -> Brush): Brush = fills.getOrPut(key, build)

    fun DrawScope.draw(time: Float) {
        if (size != keptSize) {
            shapes.clear()
            fills.clear()
            keptSize = size
        }
        // One unit is a dp on a phone of 360 dp, so the small preview shows the same picture
        val unit = min(size.width, size.height) / 360f
        when (scene) {
            GlassScene.NIGHT -> night(time, unit)
            GlassScene.HALLOWEEN -> halloween(time, unit)
            GlassScene.SNOW -> {
                mountains(1, 0.20f, secondary, 0.12f, 5, isSnowy = true)
                hills(2, unit, 0.16f, primary, 0.12f, 0f)
                pines(3, unit, 0.11f, primary, 0.14f, 8)
                hills(4, unit, 0.07f, bright, 0.16f, 2.4f)
                snow(time, unit, 48, crystals = 8)
            }
            GlassScene.OCEAN -> {
                lightRays(time)
                fish(time, unit)
                hills(1, unit, 0.05f, tertiary, 0.16f, 1f)
                seaweed(time, unit)
                bubbles(time, unit)
                waves(time, unit, listOf(primary, secondary, primary), 0.24f)
            }
            GlassScene.SAKURA -> {
                risingSun(unit)
                greatMountain(unit)
                hills(1, unit, 0.07f, primary, 0.14f, 3f)
                branch(unit)
                petals(time, unit)
            }
            GlassScene.AURORA -> {
                stars(time, unit, 34)
                aurora(time)
                mountains(1, 0.20f, secondary, 0.14f, 3, isSnowy = true)
                mountains(2, 0.11f, primary, 0.14f, 11, isSnowy = false)
            }
            GlassScene.SUNSET -> {
                sun(time, unit)
                sea(time, unit)
                birds(time, unit)
                hills(1, unit, 0.06f, tertiary, 0.20f, 4.1f)
            }
            GlassScene.GALAXY -> {
                nebula(time)
                stars(time, unit, 60)
                sparkles(time, unit, 5)
                smallPlanet(time, unit)
                planet(time, unit)
                shootingStar(time, unit)
            }
            GlassScene.FOREST -> {
                moonlight(unit)
                pines(1, unit, 0.27f, tertiary, 0.07f, 6)
                mist(time, unit, 0.80f, tertiary)
                pines(2, unit, 0.20f, secondary, 0.09f, 5)
                mist(time + 40f, unit, 0.90f, secondary)
                pines(3, unit, 0.13f, primary, 0.15f, 9)
                fireflies(time, unit)
            }
            GlassScene.CHRISTMAS -> {
                pines(1, unit, 0.17f, secondary, 0.11f, 7)
                hills(2, unit, 0.07f, bright, 0.16f, 2f)
                christmasTree(time, unit)
                stringLights(time, unit)
                snow(time, unit, 32, crystals = 5)
            }
            GlassScene.LAVA -> {
                volcano(time, unit)
                waves(time * 0.5f, unit, listOf(secondary, primary, tertiary), 0.14f)
                embers(time, unit)
            }
            GlassScene.COFFEE -> {
                beans(time, unit)
                steam(time, unit)
                cup(unit)
            }
        }
    }

    private fun DrawScope.night(time: Float, unit: Float) {
        stars(time, unit, 42)
        sparkles(time, unit, 5)
        crescent(unit)
        clouds(time, unit)
        hills(1, unit, 0.11f, tertiary, 0.10f, 0.4f)
        hills(2, unit, 0.06f, primary, 0.13f, 3.2f)
        shootingStar(time, unit)
    }

    private fun DrawScope.halloween(time: Float, unit: Float) {
        stars(time, unit, 18)
        fullMoon(unit)
        hills(1, unit, 0.13f, tertiary, 0.12f, 0.7f)
        hauntedHouse(time, unit)
        mist(time, unit, 0.88f, tertiary)
        pumpkin(time, unit, Offset(size.width * 0.14f, size.height * 0.895f), 22f)
        pumpkin(time + 3f, unit, Offset(size.width * 0.29f, size.height * 0.91f), 14f)
        pumpkin(time + 7f, unit, Offset(size.width * 0.87f, size.height * 0.90f), 17f)
        bats(time, unit)
    }

    // Light

    private fun DrawScope.glow(center: Offset, radius: Float, color: Color, alpha: Float) {
        val light = glows.getOrPut(color) {
            Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), Offset.Zero, GLOW_RADIUS)
        }
        withTransform({
            translate(center.x, center.y)
            scale(radius / GLOW_RADIUS, radius / GLOW_RADIUS, Offset.Zero)
        }) {
            drawCircle(light, GLOW_RADIUS, Offset.Zero, alpha = (alpha * strength).coerceIn(0f, 1f))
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

    /** A few big stars with four points. */
    private fun DrawScope.sparkles(time: Float, unit: Float, count: Int) {
        val star = shape(SPARKLE) { sparkle(9f * unit) }
        repeat(count) { i ->
            val twinkle = 0.5f + 0.5f * sin(time * (0.5f + 0.5f * random(i, 13)) + i * 1.7f)
            translate(size.width * (0.08f + 0.84f * random(i, 11)), size.height * (0.06f + 0.6f * random(i, 12))) {
                drawPath(star, bright, alpha = (0.12f + 0.45f * twinkle) * strength)
            }
        }
    }

    private fun Path.sparkle(radius: Float) {
        moveTo(0f, -radius)
        quadraticTo(0f, 0f, radius, 0f)
        quadraticTo(0f, 0f, 0f, radius)
        quadraticTo(0f, 0f, -radius, 0f)
        quadraticTo(0f, 0f, 0f, -radius)
        close()
    }

    private fun DrawScope.shootingStar(time: Float, unit: Float) {
        val round = floor(time / 9f).toInt()
        val progress = time % 9f / 0.9f
        if (progress >= 1f) return
        val start = Offset(size.width * (0.3f + 0.7f * random(round, 5)), size.height * 0.35f * random(round, 6))
        val head = start + Offset(-170f * unit * progress, 95f * unit * progress)
        val tail = Offset(62f * unit, -34f * unit)
        val light = fill(SHOOTING_STAR) {
            Brush.linearGradient(listOf(bright, bright.copy(alpha = 0f)), Offset.Zero, tail)
        }
        translate(head.x, head.y) {
            drawLine(
                brush = light,
                start = Offset.Zero,
                end = tail,
                strokeWidth = 1.6f * unit,
                cap = StrokeCap.Round,
                alpha = sin(progress * PI.toFloat()) * 0.8f * strength,
            )
        }
    }

    private fun DrawScope.crescent(unit: Float) {
        val center = Offset(size.width - 66f * unit, size.height * 0.17f)
        val radius = 30f * unit
        glow(center, radius * 3.4f, primary, 0.20f)
        drawCircle(primary, radius * 1.9f, center, alpha = 0.07f * strength, style = Stroke(1.2f * unit))
        val moon = shape(MOON) {
            addOval(Rect(center, radius))
            val shadow = Path().apply { addOval(Rect(center + Offset(-14f * unit, -8f * unit), radius * 0.9f)) }
            op(this, shadow, PathOperation.Difference)
        }
        val light = fill(MOON) {
            Brush.linearGradient(
                listOf(primary, secondary),
                center + Offset(radius, -radius),
                center + Offset(-radius, radius),
            )
        }
        drawPath(moon, light, alpha = 0.46f * strength)
        drawCircle(colors.background, 3f * unit, center + Offset(19f * unit, 6f * unit), alpha = 0.16f)
        drawCircle(colors.background, 2f * unit, center + Offset(12f * unit, 18f * unit), alpha = 0.16f)
    }

    private fun DrawScope.fullMoon(unit: Float) {
        val center = Offset(size.width * 0.78f, size.height * 0.19f)
        glow(center, 130f * unit, primary, 0.30f)
        drawCircle(primary, 44f * unit, center, alpha = 0.34f * strength)
        drawCircle(colors.background, 8f * unit, center + Offset(-14f * unit, -9f * unit), alpha = 0.16f)
        drawCircle(colors.background, 5f * unit, center + Offset(13f * unit, 14f * unit), alpha = 0.16f)
        drawCircle(colors.background, 6f * unit, center + Offset(17f * unit, -14f * unit), alpha = 0.13f)
    }

    private fun DrawScope.moonlight(unit: Float) {
        val center = Offset(size.width * 0.74f, size.height * 0.16f)
        glow(center, 150f * unit, secondary, 0.20f)
        drawCircle(secondary, 26f * unit, center, alpha = 0.20f * strength)
    }

    // Land

    private fun DrawScope.hills(
        key: Int,
        unit: Float,
        height: Float,
        color: Color,
        alpha: Float,
        phase: Float,
    ) {
        val top = size.height * (1f - height)
        val ridge = shape(RIDGE + key) {
            for (step in 0..24) {
                val x = size.width * step / 24f
                val y = top + sin(step / 24f * TAU * 0.8f + phase) * 18f * unit
                if (step == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        land(key, unit, ridge, top - 18f * unit, color, alpha)
    }

    /** The land under a [ridge]. It fades to the bottom and has a thin light on its edge. */
    private fun DrawScope.land(key: Int, unit: Float, ridge: Path, top: Float, color: Color, alpha: Float) {
        val body = shape(BODY + key) {
            addPath(ridge)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        val fade = fill(BODY + key) {
            Brush.verticalGradient(listOf(color, color.copy(alpha = 0.45f)), top, size.height)
        }
        drawPath(body, fade, alpha = alpha * 1.25f * strength)
        drawPath(
            ridge,
            color,
            alpha = alpha * 1.3f * strength,
            style = Stroke(1.1f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }

    private fun DrawScope.mountains(
        key: Int,
        height: Float,
        color: Color,
        alpha: Float,
        seed: Int,
        isSnowy: Boolean,
    ) {
        val unit = min(size.width, size.height) / 360f
        val points = List(9) { step ->
            val peak = if (step % 2 == 0) 0.02f else -0.05f - 0.06f * random(step, seed)
            Offset(size.width * step / 8f, size.height * (1f - height + peak))
        }
        val ridge = shape(RIDGE + key) {
            points.forEachIndexed { step, point ->
                if (step == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
            }
        }
        land(key, unit, ridge, size.height * (1f - height - 0.11f), color, alpha)
        if (!isSnowy) return
        val caps = shape(CAPS + key) {
            for (step in 1..7 step 2) snowCap(points[step - 1], points[step], points[step + 1], 0.36f)
        }
        drawPath(caps, bright, alpha = alpha * 1.4f * strength)
    }

    /** Snow from the [peak] down to a part of both slopes, with an uneven edge. */
    private fun Path.snowCap(left: Offset, peak: Offset, right: Offset, part: Float) {
        val from = peak + (left - peak) * part
        val to = peak + (right - peak) * part
        moveTo(peak.x, peak.y)
        lineTo(from.x, from.y)
        val depth = (from.y - peak.y) * 0.3f
        for (i in 1..3) {
            val point = from + (to - from) * (i / 4f)
            lineTo(point.x, point.y + if (i % 2 == 0) depth else -depth)
        }
        lineTo(to.x, to.y)
        close()
    }

    private fun DrawScope.greatMountain(unit: Float) {
        val peak = Offset(size.width * 0.32f, size.height * 0.76f)
        val left = Offset(-size.width * 0.22f, size.height * 0.96f)
        val right = Offset(size.width * 0.86f, size.height * 0.96f)
        val slope = 16f * unit
        val body = shape(GREAT_MOUNTAIN) {
            moveTo(left.x, left.y)
            quadraticTo(size.width * 0.14f, size.height * 0.90f, peak.x - slope, peak.y)
            lineTo(peak.x + slope, peak.y)
            quadraticTo(size.width * 0.50f, size.height * 0.90f, right.x, right.y)
            close()
        }
        val fade = fill(GREAT_MOUNTAIN) {
            Brush.verticalGradient(listOf(secondary, secondary.copy(alpha = 0f)), peak.y, left.y)
        }
        drawPath(body, fade, alpha = 0.26f * strength)
        val cap = shape(CAPS) {
            val bottom = peak.y + size.height * 0.05f
            moveTo(peak.x - slope, peak.y)
            lineTo(peak.x + slope, peak.y)
            lineTo(peak.x + slope * 2.4f, bottom)
            lineTo(peak.x + slope * 1.2f, bottom - 9f * unit)
            lineTo(peak.x + slope * 0.4f, bottom + 5f * unit)
            lineTo(peak.x - slope * 0.5f, bottom - 10f * unit)
            lineTo(peak.x - slope * 1.3f, bottom + 2f * unit)
            lineTo(peak.x - slope * 2.4f, bottom)
            close()
            // Never outside the slopes
            op(this, body, PathOperation.Intersect)
        }
        drawPath(cap, bright, alpha = 0.30f * strength)
    }

    private fun DrawScope.risingSun(unit: Float) {
        val center = Offset(size.width * 0.24f, size.height * 0.25f)
        glow(center, 120f * unit, primary, 0.16f)
        drawCircle(primary, 46f * unit, center, alpha = 0.13f * strength)
    }

    private fun DrawScope.pines(key: Int, unit: Float, height: Float, color: Color, alpha: Float, count: Int) {
        val base = size.height * (1f - height * 0.35f)
        val trees = shape(TREES + key) {
            repeat(count) { i ->
                val x = size.width * (i + 0.5f) / count + (random(i, count) - 0.5f) * 20f * unit
                val tree = size.height * height * (0.62f + 0.38f * random(i, count + 1))
                pine(x, base, tree, 0.15f)
            }
            addRect(Rect(0f, base - size.height * height * 0.1f, size.width, size.height))
        }
        val fade = fill(TREES + key) {
            Brush.verticalGradient(
                listOf(color, color.copy(alpha = 0.5f)),
                size.height * (1f - height * 1.35f),
                size.height,
            )
        }
        drawPath(trees, fade, alpha = alpha * 1.25f * strength)
    }

    private fun Path.pine(x: Float, base: Float, height: Float, width: Float) {
        repeat(3) { tier ->
            val top = base - height * (1f - tier * 0.24f)
            val half = height * (width + tier * 0.07f)
            moveTo(x, top)
            // The branches hang a little
            quadraticTo(x + half * 0.35f, top + height * 0.30f, x + half, top + height * 0.42f)
            quadraticTo(x, top + height * 0.36f, x - half, top + height * 0.42f)
            quadraticTo(x - half * 0.35f, top + height * 0.30f, x, top)
            close()
        }
    }

    // Sky

    private fun DrawScope.clouds(time: Float, unit: Float) {
        val cloud = shape(CLOUD) {
            addOval(Rect(0f, 14f * unit, 96f * unit, 32f * unit))
            addOval(Rect(16f * unit, 4f * unit, 50f * unit, 30f * unit))
            addOval(Rect(40f * unit, -4f * unit, 80f * unit, 30f * unit))
        }
        repeat(3) { i ->
            val travel = fraction(random(i, 21) + time * (0.0035f + 0.002f * i))
            translate(travel * (size.width + 110f * unit) - 100f * unit, size.height * (0.13f + 0.10f * i)) {
                drawPath(cloud, secondary, alpha = 0.10f * strength)
            }
        }
    }

    /** Wide soft light that drifts over the ground. */
    private fun DrawScope.mist(time: Float, unit: Float, height: Float, color: Color) {
        repeat(3) { i ->
            val x = size.width * (0.15f + 0.35f * i) + sin(time * 0.12f + i * 2f) * 40f * unit
            withTransform({
                translate(x, size.height * height)
                scale(1f, 0.22f, Offset.Zero)
            }) {
                glow(Offset.Zero, 150f * unit, color, 0.20f)
            }
        }
    }

    private fun DrawScope.aurora(time: Float) {
        repeat(3) { layer ->
            val color = if (layer == 0) {
                primary
            } else if (layer == 1) {
                secondary
            } else {
                tertiary
            }
            val height = size.height * (0.30f + layer * 0.05f)
            val light = fill(AURORA + layer) {
                Brush.verticalGradient(listOf(color.copy(alpha = 0f), color, color.copy(alpha = 0f)), 0f, height)
            }
            // Strips on whole pixels that only touch: an overlap or a gap would show as a bar
            repeat(AURORA_STRIPS) { i ->
                val x = i / (AURORA_STRIPS - 1f)
                val left = round(size.width * i / AURORA_STRIPS)
                val right = round(size.width * (i + 1) / AURORA_STRIPS)
                val top = size.height * (0.05f + layer * 0.05f) +
                    sin(x * TAU * 0.9f + time * 0.24f + layer * 1.9f) * size.height * 0.045f
                val shine = 0.5f + 0.5f * sin(x * TAU * 1.6f - time * 0.4f + layer * 2.2f)
                translate(left, top) {
                    drawRect(light, Offset.Zero, Size(right - left, height), alpha = 0.28f * shine * strength)
                }
            }
        }
    }

    private fun DrawScope.nebula(time: Float) {
        val drift = sin(time * 0.1f) * size.width * 0.05f
        glow(Offset(size.width * 0.25f + drift, size.height * 0.34f), size.width * 0.65f, tertiary, 0.20f)
        glow(Offset(size.width * 0.75f - drift, size.height * 0.56f), size.width * 0.6f, secondary, 0.18f)
        glow(Offset(size.width * 0.4f, size.height * 0.8f + drift), size.width * 0.6f, primary, 0.16f)
    }

    private fun DrawScope.planet(time: Float, unit: Float) {
        val radius = 30f * unit
        val ring = Size(radius * 3.7f, radius * 0.95f)
        val corner = Offset(-ring.width / 2, -ring.height / 2)
        val light = fill(PLANET) {
            Brush.linearGradient(
                listOf(tertiary, primary, colors.primaryContainer),
                Offset(-radius, -radius),
                Offset(radius, radius),
            )
        }
        val line = Stroke(3.4f * unit)
        translate(size.width * 0.80f, size.height * 0.20f + sin(time * 0.4f) * 4f * unit) {
            glow(Offset.Zero, radius * 2.6f, primary, 0.22f)
            rotate(-20f, Offset.Zero) {
                drawArc(secondary, 180f, 180f, false, corner, ring, alpha = 0.36f * strength, style = line)
            }
            drawCircle(light, radius, Offset.Zero, alpha = 0.6f * strength)
            rotate(-20f, Offset.Zero) {
                drawArc(secondary, 0f, 180f, false, corner, ring, alpha = 0.50f * strength, style = line)
            }
        }
    }

    private fun DrawScope.smallPlanet(time: Float, unit: Float) {
        val radius = 13f * unit
        val light = fill(SMALL_PLANET) {
            Brush.linearGradient(
                listOf(secondary, secondary.copy(alpha = 0.15f)),
                Offset(-radius, -radius),
                Offset(radius, radius),
            )
        }
        val center = Offset(size.width * 0.15f, size.height * 0.68f + sin(time * 0.3f + 2f) * 5f * unit)
        translate(center.x, center.y) {
            drawCircle(light, radius, Offset.Zero, alpha = 0.5f * strength)
        }
        val angle = time * 0.25f
        val moon = center + Offset(cos(angle) * radius * 2.2f, sin(angle) * radius * 0.8f)
        drawCircle(bright, 2.4f * unit, moon, alpha = 0.4f * strength)
    }

    private fun DrawScope.sun(time: Float, unit: Float) {
        val center = Offset(size.width * 0.5f, size.height * 0.76f)
        val radius = 92f * unit
        glow(center, radius * (2.5f + 0.08f * sin(time * 0.6f)), secondary, 0.30f)
        // Stripes that get thinner toward the top, as in an old poster. The sea hides the rest.
        val disc = shape(SUN) {
            val stripes = 7
            repeat(stripes) { i ->
                val top = center.y - radius + 2f * radius * i / stripes
                val bottom = min(top + 2f * radius / stripes, size.height * HORIZON)
                val start = top + radius * 0.035f * i
                if (start < bottom) addRect(Rect(center.x - radius, start, center.x + radius, bottom))
            }
            op(this, Path().apply { addOval(Rect(center, radius)) }, PathOperation.Intersect)
        }
        val light = fill(SUN) {
            Brush.verticalGradient(listOf(secondary, primary, tertiary), center.y - radius, center.y + radius)
        }
        drawPath(disc, light, alpha = 0.34f * strength)
    }

    /** Water with the light of the sun on it. */
    private fun DrawScope.sea(time: Float, unit: Float) {
        val top = size.height * HORIZON
        val water = fill(SEA) {
            Brush.verticalGradient(listOf(primary, primary.copy(alpha = 0.3f)), top, size.height)
        }
        drawRect(water, Offset(0f, top), Size(size.width, size.height - top), alpha = 0.16f * strength)
        repeat(8) { i ->
            val y = top + (8f + 14f * i) * unit
            val half = (76f - 5f * i + 14f * sin(time * 0.9f + i * 1.9f)) * unit
            val x = size.width * 0.5f + sin(time * 0.5f + i * 2.3f) * 9f * unit
            drawLine(
                secondary,
                Offset(x - half, y),
                Offset(x + half, y),
                2.2f * unit,
                StrokeCap.Round,
                alpha = (0.34f - 0.03f * i) * strength,
            )
        }
    }

    // Halloween

    private fun DrawScope.hauntedHouse(time: Float, unit: Float) {
        val x = size.width * 0.60f
        val base = size.height * 0.875f
        fun Path.at(left: Float, top: Float, right: Float, bottom: Float) =
            addRect(Rect(x + left * unit, base + top * unit, x + right * unit, base + bottom * unit))

        // Same direction as addRect, else the parts cut holes in each other where they overlap
        fun Path.roof(left: Float, right: Float, bottom: Float, top: Float) {
            moveTo(x + right * unit, base + bottom * unit)
            lineTo(x + (left + right) / 2 * unit, base + top * unit)
            lineTo(x + left * unit, base + bottom * unit)
            close()
        }
        val house = shape(HOUSE) {
            at(-34f, -44f, 34f, 16f)
            roof(-40f, 40f, -44f, -74f)
            at(18f, -84f, 36f, -40f)
            roof(13f, 41f, -84f, -116f)
            at(-26f, -80f, -18f, -54f)
        }
        drawPath(house, secondary, alpha = 0.22f * strength)
        val windows = shape(WINDOWS) {
            at(-22f, -32f, -10f, -16f)
            at(6f, -32f, 18f, -16f)
            at(23f, -74f, 31f, -60f)
        }
        val flicker = 0.7f + 0.3f * sin(time * 3f) * sin(time * 1.3f)
        glow(Offset(x, base - 24f * unit), 52f * unit, primary, 0.20f * flicker)
        drawPath(windows, primary, alpha = 0.55f * flicker * strength)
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
                alpha = 0.24f * strength,
            )
        }
        drawLine(
            tertiary,
            center + Offset(0f, -r * 0.7f),
            center + Offset(r * 0.18f, -r * 1.1f),
            3f * unit,
            alpha = 0.4f,
        )
        val face = shape(FACE + radius.toInt()) {
            for (side in floatArrayOf(-0.42f, 0.42f)) {
                moveTo(center.x + side * r, center.y - r * 0.35f)
                lineTo(center.x + (side - 0.2f) * r, center.y)
                lineTo(center.x + (side + 0.2f) * r, center.y)
                close()
            }
            moveTo(center.x - r * 0.62f, center.y + r * 0.2f)
            quadraticTo(center.x, center.y + r * 0.78f, center.x + r * 0.62f, center.y + r * 0.2f)
            quadraticTo(center.x, center.y + r * 0.42f, center.x - r * 0.62f, center.y + r * 0.2f)
            close()
        }
        drawPath(face, colors.secondaryContainer, alpha = 0.35f + 0.35f * flicker)
    }

    // Snow

    private fun DrawScope.snow(time: Float, unit: Float, count: Int, crystals: Int) {
        val arms = shape(CRYSTAL) { crystal() }
        repeat(count) { i ->
            val depth = 0.35f + 0.65f * random(i, 1)
            val y = fraction(random(i, 2) + time * 0.030f * depth) * (size.height + 20f * unit) - 10f * unit
            val x = random(i, 3) * size.width + sin(time * 0.7f * depth + i) * 12f * unit
            if (i < crystals) {
                val radius = (5f + 6f * depth) * unit
                withTransform({
                    translate(x, y)
                    rotate(time * 12f * (depth - 0.6f) + i * 20f, Offset.Zero)
                    scale(radius / CRYSTAL_RADIUS, radius / CRYSTAL_RADIUS, Offset.Zero)
                }) {
                    val line = Stroke(unit * CRYSTAL_RADIUS / radius, cap = StrokeCap.Round)
                    drawPath(arms, bright, alpha = 0.45f * strength, style = line)
                }
            } else {
                drawCircle(bright, 2.3f * depth * unit, Offset(x, y), alpha = 0.5f * depth * strength)
            }
        }
    }

    private fun Path.crystal() {
        repeat(6) { arm ->
            fun at(distance: Float, turn: Float) = Offset(
                cos(arm * TAU / 6f + turn) * distance * CRYSTAL_RADIUS,
                sin(arm * TAU / 6f + turn) * distance * CRYSTAL_RADIUS,
            )
            val top = at(1f, 0f)
            val knot = at(0.58f, 0f)
            moveTo(0f, 0f)
            lineTo(top.x, top.y)
            for (turn in floatArrayOf(-0.30f, 0.30f)) {
                val twig = at(0.86f, turn)
                moveTo(knot.x, knot.y)
                lineTo(twig.x, twig.y)
            }
        }
    }

    private fun DrawScope.christmasTree(time: Float, unit: Float) {
        val x = size.width * 0.80f
        val base = size.height * 0.955f
        val height = 150f * unit
        val tree = shape(TREES) {
            pine(x, base, height, 0.16f)
            addRect(Rect(x - 6f * unit, base - height * 0.12f, x + 6f * unit, base + 8f * unit))
        }
        drawPath(tree, secondary, alpha = 0.30f * strength)
        repeat(9) { i ->
            val down = 0.24f + 0.62f * (i / 8f)
            val side = sin(i * 2.4f) * height * 0.22f * down
            val on = 0.5f + 0.5f * sin(time * 1.4f + i * 1.9f)
            val color = if (i % 3 == 0) {
                primary
            } else if (i % 3 == 1) {
                tertiary
            } else {
                bright
            }
            val center = Offset(x + side, base - height * (1f - down))
            glow(center, 11f * unit, color, 0.45f * on)
            drawCircle(color, 2.8f * unit, center, alpha = (0.35f + 0.55f * on) * strength)
        }
        val star = shape(SPARKLE) { sparkle(14f * unit) }
        val top = Offset(x, base - height)
        glow(top, 34f * unit, tertiary, 0.45f + 0.15f * sin(time * 1.2f))
        translate(top.x, top.y) { drawPath(star, tertiary, alpha = 0.9f * strength) }
    }

    private fun DrawScope.stringLights(time: Float, unit: Float) {
        val y = size.height * 0.125f
        val sag = 30f * unit
        val spans = 3
        val wire = shape(WIRE) {
            repeat(spans) { span ->
                val left = size.width * span / spans
                val right = size.width * (span + 1) / spans
                moveTo(left, y)
                quadraticTo((left + right) / 2, y + sag * 2, right, y)
            }
        }
        drawPath(wire, secondary, alpha = 0.35f * strength, style = Stroke(1.2f * unit))
        repeat(spans * 5) { index ->
            val t = (index % 5 + 0.5f) / 5f
            val left = size.width * (index / 5) / spans
            val center = Offset(left + size.width / spans * t, y + 4f * sag * t * (1f - t) + 6f * unit)
            val on = 0.5f + 0.5f * sin(time * 1.6f + index * 2.1f)
            val color = if (index % 3 == 0) {
                primary
            } else if (index % 3 == 1) {
                tertiary
            } else {
                secondary
            }
            glow(center, 16f * unit, color, 0.55f * on)
            drawCircle(color, 3.4f * unit, center, alpha = (0.35f + 0.6f * on) * strength)
        }
    }

    // Water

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
            drawPath(path, color, alpha = 0.11f * strength)
        }
    }

    private fun DrawScope.lightRays(time: Float) {
        val end = size.height * 0.62f
        val light = fill(RAY) { Brush.verticalGradient(listOf(primary, primary.copy(alpha = 0f)), 0f, end) }
        val ray = shape(RAY) {
            moveTo(0f, 0f)
            lineTo(size.width * 0.09f, 0f)
            lineTo(-size.width * 0.02f, end)
            lineTo(-size.width * 0.26f, end)
            close()
        }
        repeat(4) { i ->
            val x = size.width * (0.1f + 0.27f * i) + sin(time * 0.22f + i * 1.7f) * size.width * 0.06f
            translate(x, 0f) {
                drawPath(ray, light, alpha = (0.10f + 0.05f * sin(time * 0.5f + i * 2f)) * strength)
            }
        }
    }

    private fun DrawScope.seaweed(time: Float, unit: Float) {
        repeat(9) { i ->
            // In two groups, so the middle stays open
            val x = size.width * if (i < 5) 0.03f + 0.045f * i else 0.79f + 0.05f * (i - 5)
            val height = (54f + 62f * random(i, 31)) * unit
            val bottom = size.height * 0.98f
            val sway = sin(time * 0.8f + i * 0.9f) * 13f * unit
            path.reset()
            path.moveTo(x, bottom)
            path.cubicTo(
                x - 12f * unit,
                bottom - height * 0.35f,
                x + 12f * unit + sway * 0.4f,
                bottom - height * 0.65f,
                x + sway,
                bottom - height,
            )
            drawPath(
                path,
                if (i % 2 == 0) secondary else tertiary,
                alpha = 0.30f * strength,
                style = Stroke((4f + 2f * random(i, 32)) * unit, cap = StrokeCap.Round),
            )
        }
    }

    private fun DrawScope.bubbles(time: Float, unit: Float) {
        val line = Stroke(0.9f * unit)
        repeat(20) { i ->
            val radius = (2f + 6f * random(i, 1)) * unit
            val rise = fraction(random(i, 2) + time * (0.022f + 0.025f * random(i, 3)))
            val x = random(i, 4) * size.width + sin(time * 1.2f + i) * 6f * unit
            val center = Offset(x, size.height * (1f - rise))
            val alpha = 0.42f * min(1f, (1f - rise) * 4f) * strength
            drawCircle(bright, radius, center, alpha = alpha * 0.16f)
            drawCircle(bright, radius, center, alpha = alpha, style = line)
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
                drawPath(path, if (i % 3 == 0) tertiary else secondary, alpha = 0.28f * strength)
                drawCircle(colors.background, 1.1f * unit, Offset(side * length * 0.28f, -length * 0.05f), alpha = 0.6f)
            }
        }
    }

    // Blossom

    private fun DrawScope.branch(unit: Float) {
        val wood = shape(BRANCH) {
            moveTo(size.width, size.height * 0.05f)
            quadraticTo(size.width * 0.78f, size.height * 0.07f, size.width * 0.52f, size.height * 0.15f)
            moveTo(size.width * 0.8f, size.height * 0.078f)
            quadraticTo(size.width * 0.76f, size.height * 0.13f, size.width * 0.78f, size.height * 0.2f)
            moveTo(size.width * 0.66f, size.height * 0.105f)
            quadraticTo(size.width * 0.60f, size.height * 0.085f, size.width * 0.57f, size.height * 0.07f)
        }
        drawPath(wood, secondary, alpha = 0.34f * strength, style = Stroke(3f * unit, cap = StrokeCap.Round))
        val flowers = shape(FLOWERS) { forEachFlower(unit) { center, radius, i -> flower(center, radius, i * 0.3f) } }
        drawPath(flowers, primary, alpha = 0.42f * strength)
        forEachFlower(unit) { center, radius, _ ->
            drawCircle(tertiary, radius * 0.2f, center, alpha = 0.6f * strength)
        }
    }

    private inline fun DrawScope.forEachFlower(unit: Float, action: (Offset, Float, Int) -> Unit) {
        for (i in 0 until FLOWER_SPOTS.size / 2) {
            action(
                Offset(size.width * FLOWER_SPOTS[i * 2], size.height * FLOWER_SPOTS[i * 2 + 1]),
                (8f + 4f * random(i, 8)) * unit,
                i,
            )
        }
    }

    private fun Path.flower(center: Offset, radius: Float, turn: Float) {
        repeat(5) { petal ->
            val angle = petal * TAU / 5f + turn
            fun at(distance: Float, side: Float) =
                center + Offset(sin(angle + side) * distance * radius, -cos(angle + side) * distance * radius)
            moveTo(center.x, center.y)
            val left = at(0.95f, -0.62f)
            val right = at(0.95f, 0.62f)
            val top = at(1f, 0f)
            quadraticTo(left.x, left.y, top.x, top.y)
            quadraticTo(right.x, right.y, center.x, center.y)
            close()
        }
    }

    private fun DrawScope.petals(time: Float, unit: Float) {
        repeat(24) { i ->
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

    private fun DrawScope.fireflies(time: Float, unit: Float) {
        repeat(20) { i ->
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

    // Fire

    private fun DrawScope.volcano(time: Float, unit: Float) {
        val x = size.width * 0.5f
        val top = size.height * 0.70f
        val bottom = size.height
        val mouth = 26f * unit
        val body = shape(VOLCANO) {
            moveTo(x - mouth, top)
            quadraticTo(x, top + 12f * unit, x + mouth, top)
            quadraticTo(x + 70f * unit, bottom - size.height * 0.10f, x + size.width * 0.52f, bottom)
            lineTo(x - size.width * 0.52f, bottom)
            quadraticTo(x - 70f * unit, bottom - size.height * 0.10f, x - mouth, top)
            close()
        }
        val fade = fill(VOLCANO) {
            Brush.verticalGradient(listOf(tertiary, tertiary.copy(alpha = 0.25f)), top, bottom)
        }
        val heat = 0.75f + 0.25f * sin(time * 0.9f)
        glow(Offset(x, top), 120f * unit, primary, 0.30f * heat)
        drawPath(body, fade, alpha = 0.22f * strength)
        val streams = shape(STREAMS) {
            for ((start, bend, end) in listOf(Triple(-10f, -34f, -30f), Triple(3f, 12f, 4f), Triple(15f, 30f, 48f))) {
                moveTo(x + start * unit, top + 7f * unit)
                quadraticTo(
                    x + bend * unit,
                    top + size.height * 0.07f,
                    x + end * unit,
                    top + size.height * 0.17f,
                )
            }
        }
        val line = Stroke(3.4f * unit, cap = StrokeCap.Round)
        drawPath(streams, primary, alpha = 0.55f * heat * strength, style = line)
    }

    private fun DrawScope.embers(time: Float, unit: Float) {
        repeat(36) { i ->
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

    // Coffee

    private fun DrawScope.beans(time: Float, unit: Float) {
        val groove = shape(BEAN) {
            moveTo(0f, -0.85f * BEAN_LENGTH)
            cubicTo(
                0.5f * BEAN_LENGTH,
                -0.3f * BEAN_LENGTH,
                -0.5f * BEAN_LENGTH,
                0.3f * BEAN_LENGTH,
                0f,
                0.85f * BEAN_LENGTH,
            )
        }
        repeat(13) { i ->
            val center = Offset(
                random(i, 1) * size.width,
                size.height * random(i, 2) * 0.86f + sin(time * 0.35f + i) * 9f * unit,
            )
            val length = (9f + 7f * random(i, 3)) * unit
            withTransform({
                translate(center.x, center.y)
                rotate(random(i, 4) * 360f + time * 3f * (random(i, 5) - 0.5f), Offset.Zero)
                scale(length / BEAN_LENGTH, length / BEAN_LENGTH, Offset.Zero)
            }) {
                drawOval(
                    primary,
                    Offset(-BEAN_LENGTH * 0.62f, -BEAN_LENGTH),
                    Size(BEAN_LENGTH * 1.24f, BEAN_LENGTH * 2f),
                    alpha = 0.18f * strength,
                )
                val line = Stroke(1.6f * unit * BEAN_LENGTH / length, cap = StrokeCap.Round)
                drawPath(groove, colors.background, alpha = 0.6f, style = line)
            }
        }
    }

    private fun DrawScope.cup(unit: Float) {
        val x = size.width * 0.5f
        val top = size.height * 0.86f
        val wide = 58f * unit
        val deep = 62f * unit
        val body = shape(CUP) {
            moveTo(x - wide, top)
            cubicTo(x - wide, top + deep * 0.75f, x - wide * 0.6f, top + deep, x - wide * 0.4f, top + deep)
            lineTo(x + wide * 0.4f, top + deep)
            cubicTo(x + wide * 0.6f, top + deep, x + wide, top + deep * 0.75f, x + wide, top)
            close()
        }
        val fade = fill(CUP) {
            Brush.verticalGradient(listOf(secondary, secondary.copy(alpha = 0.5f)), top, top + deep)
        }
        glow(Offset(x, top), 120f * unit, primary, 0.14f)
        drawArc(
            secondary,
            -80f,
            170f,
            false,
            Offset(x + wide * 0.62f, top + 9f * unit),
            Size(36f * unit, 32f * unit),
            alpha = 0.28f * strength,
            style = Stroke(6f * unit, cap = StrokeCap.Round),
        )
        drawPath(body, fade, alpha = 0.30f * strength)
        val rim = Size(wide * 2f, 17f * unit)
        drawOval(secondary, Offset(x - wide, top - rim.height / 2), rim, alpha = 0.30f * strength)
        val coffee = Size(wide * 1.76f, 11f * unit)
        drawOval(primary, Offset(x - wide * 0.88f, top - coffee.height / 2), coffee, alpha = 0.40f * strength)
        drawOval(
            secondary,
            Offset(x - wide * 1.45f, top + deep - 6f * unit),
            Size(wide * 2.9f, 13f * unit),
            alpha = 0.20f * strength,
        )
    }

    private fun DrawScope.steam(time: Float, unit: Float) {
        val bottom = size.height * 0.855f
        val line = Stroke(11f * unit, cap = StrokeCap.Round)
        val light = fill(STEAM) {
            Brush.verticalGradient(
                listOf(bright.copy(alpha = 0f), bright, bright.copy(alpha = 0f)),
                bottom - size.height * 0.42f,
                bottom,
            )
        }
        repeat(3) { i ->
            val x = size.width * 0.5f + (i - 1) * 30f * unit
            val height = size.height * (0.32f + 0.1f * random(i, 6))
            path.reset()
            for (step in 0..20) {
                val t = step / 20f
                val sway = sin(t * TAU * 1.2f - time * 0.7f + i * 1.6f) * (4f + 24f * t) * unit
                if (step == 0) path.moveTo(x + sway, bottom) else path.lineTo(x + sway, bottom - height * t)
            }
            drawPath(path, light, alpha = 0.14f * strength, style = line)
        }
    }

    /** Names of the things that are kept. Land takes the numbers after its own. */
    private companion object {
        const val RIDGE = 100
        const val BODY = 200
        const val CAPS = 300
        const val TREES = 400
        const val AURORA = 500
        const val FACE = 600
        const val SPARKLE = 1
        const val SHOOTING_STAR = 2
        const val MOON = 3
        const val CLOUD = 4
        const val GREAT_MOUNTAIN = 5
        const val PLANET = 6
        const val SMALL_PLANET = 7
        const val SUN = 8
        const val SEA = 9
        const val HOUSE = 10
        const val WINDOWS = 11
        const val CRYSTAL = 12
        const val WIRE = 13
        const val RAY = 14
        const val BRANCH = 15
        const val FLOWERS = 16
        const val VOLCANO = 17
        const val STREAMS = 18
        const val BEAN = 19
        const val CUP = 20
        const val STEAM = 21

        const val HORIZON = 0.815f
        const val AURORA_STRIPS = 72
        const val CRYSTAL_RADIUS = 20f
        const val BEAN_LENGTH = 20f
        val FLOWER_SPOTS = floatArrayOf(
            0.53f, 0.148f, 0.63f, 0.12f, 0.72f, 0.083f, 0.78f, 0.195f, 0.77f, 0.14f, 0.88f, 0.07f, 0.57f, 0.07f,
        )
    }
}
