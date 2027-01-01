package tachiyomi.presentation.core.components.glass

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** True inside the themes of the app; false in a plain preview. */
val LocalGlassTheme = staticCompositionLocalOf { false }

/** False when glass panels should be almost opaque instead of blurring what is behind them. */
val LocalGlassBlur = staticCompositionLocalOf { true }

/** True when the user wants the app to do as little extra work as possible. */
val LocalLightMode = staticCompositionLocalOf { false }

/** Room that a screen leaves free at the bottom for the floating navigation bar. */
val LocalBottomBarPadding = compositionLocalOf { 0.dp }

/** Content that a glass panel above it can blur, or null outside a glass screen. */
val LocalGlassSource = compositionLocalOf<GlassSource?> { null }

/** How far the lower edge of a top bar melts into the screen. */
val TopBarFade = 20.dp

private val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Stable
class GlassSource internal constructor(internal val layer: GraphicsLayer, internal val isBlurred: Boolean) {
    internal var origin by mutableStateOf(Offset.Zero)
}

/** Null when the glass theme is off. */
@Composable
fun rememberGlassSource(): GlassSource? {
    if (!LocalGlassTheme.current) return null
    val layer = rememberGraphicsLayer()
    val isBlurred = supportsBlur && LocalGlassBlur.current
    return remember(layer, isBlurred) { GlassSource(layer, isBlurred) }
}

/** Draws the content as usual and keeps a copy that [glassPanel] can blur. */
fun Modifier.glassSource(source: GlassSource?): Modifier {
    if (source == null || !source.isBlurred) return this
    return onGloballyPositioned { source.origin = it.positionInRoot() }
        .drawWithContent {
            source.layer.record { this@drawWithContent.drawContent() }
            drawLayer(source.layer)
        }
}

/**
 * A pane of frosted glass. It blurs what [source] shows behind it. Before Android 12 there is no fast blur, and
 * the user can turn it off. The pane is then almost opaque to keep its text readable.
 */
@Composable
fun Modifier.glassPanel(
    source: GlassSource,
    shape: Shape = RectangleShape,
    blurRadius: Dp = 24.dp,
    fadeBottom: Dp = 0.dp,
    alpha: () -> Float = { 1f },
): Modifier {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val background = colors.background
    val tint = if (isDark) colors.surfaceContainerHigh.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.55f)
    val opaque = colors.surfaceContainer.copy(alpha = 0.95f)
    val radius = with(LocalDensity.current) { blurRadius.toPx() }
    val blurred = rememberGraphicsLayer()
    val effect = remember(radius) { BlurEffect(radius, radius, TileMode.Clamp) }
    var origin by remember { mutableStateOf(Offset.Zero) }

    return this
        .clip(shape)
        .onGloballyPositioned { origin = it.positionInRoot() }
        .drawBehind {
            val visible = alpha().coerceIn(0f, 1f)
            if (visible == 0f) return@drawBehind
            drawFadingOut(fadeBottom.toPx()) {
                if (!source.isBlurred) {
                    drawRect(opaque, alpha = visible)
                    return@drawFadingOut
                }
                val offset = source.origin - origin
                blurred.renderEffect = effect
                blurred.alpha = visible
                blurred.record {
                    drawRect(background)
                    translate(offset.x, offset.y) { drawLayer(source.layer) }
                }
                drawLayer(blurred)
                drawRect(tint, alpha = visible)
            }
        }
}

/** Lets the last [distance] pixels melt into what is below, so there is no hard line. */
private inline fun DrawScope.drawFadingOut(distance: Float, draw: DrawScope.() -> Unit) {
    if (distance <= 0f) {
        draw()
        return
    }
    val canvas = drawContext.canvas
    canvas.saveLayer(size.toRect(), Paint())
    draw()
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Black, Color.Transparent),
            startY = size.height - distance,
            endY = size.height,
        ),
        blendMode = BlendMode.DstIn,
    )
    canvas.restore()
}

/** Like [blur], but leaves the content sharp when the user turned blur off. */
@Composable
fun Modifier.glassBlur(radius: Dp): Modifier = if (LocalGlassBlur.current) blur(radius) else this

/** Background for a custom top bar: glass inside a glass screen, else the plain surface color. */
@Composable
fun Modifier.topBarSurface(): Modifier {
    val source = LocalGlassSource.current ?: return background(MaterialTheme.colorScheme.surface)
    return glassPanel(source, fadeBottom = TopBarFade)
}

/** Thin light edge, brighter at the top, as on a real pane of glass. */
@Composable
fun Modifier.glassEdge(shape: Shape): Modifier {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val light = if (isDark) Color.White else MaterialTheme.colorScheme.primary
    return border(
        width = 1.dp,
        brush = Brush.verticalGradient(listOf(light.copy(alpha = 0.24f), light.copy(alpha = 0.05f))),
        shape = shape,
    )
}

/** Color of a translucent card that lies directly on the backdrop. */
@Composable
fun glassCardColor(): Color {
    val colors = MaterialTheme.colorScheme
    return if (colors.background.luminance() < 0.5f) {
        colors.primary.copy(alpha = 0.09f)
    } else {
        Color.White.copy(alpha = 0.6f)
    }
}

/** Rounded translucent card with a thin light edge. */
@Composable
fun Modifier.glassCard(shape: Shape): Modifier {
    return this
        .clip(shape)
        .background(glassCardColor())
        .glassEdge(shape)
}

/** The theme's background with two soft glows. */
@Composable
internal fun Modifier.glassBackdrop(): Modifier {
    val colors = MaterialTheme.colorScheme
    val background = colors.background
    val isBlack = background == Color.Black
    val strength = if (background.luminance() < 0.5f) 0.26f else 0.16f
    val upperGlow = colors.primary.copy(alpha = strength)
    val lowerGlow = colors.tertiary.copy(alpha = strength * 0.6f)
    return drawWithCache {
        val radius = size.maxDimension * 0.55f
        val upper = Brush.radialGradient(
            colors = listOf(upperGlow, Color.Transparent),
            center = Offset(size.width * 0.95f, 0f),
            radius = radius.coerceAtLeast(1f),
        )
        val lower = Brush.radialGradient(
            colors = listOf(lowerGlow, Color.Transparent),
            center = Offset(0f, size.height * 0.95f),
            radius = radius.coerceAtLeast(1f),
        )
        onDrawBehind {
            drawRect(background)
            if (!isBlack) {
                drawRect(upper)
                drawRect(lower)
            }
        }
    }
}

/** Shrinks a little while pressed and springs back with a soft bounce. */
@Composable
fun Modifier.bouncyPress(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.94f,
): Modifier {
    if (!LocalGlassTheme.current || LocalLightMode.current) return this
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "bouncyPress",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
