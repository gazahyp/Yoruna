package tachiyomi.presentation.core.components.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** The light edge of [glassEdge] for components that take a border. */
@Composable
fun glassBorder(): BorderStroke {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val light = if (isDark) Color.White else MaterialTheme.colorScheme.primary
    return BorderStroke(
        width = 1.dp,
        brush = Brush.verticalGradient(listOf(light.copy(alpha = 0.24f), light.copy(alpha = 0.05f))),
    )
}

/** One bubble in a list. Bubbles that belong together nearly touch, and only the outer corners are fully round. */
@Composable
fun Modifier.glassSegment(isFirst: Boolean, isLast: Boolean): Modifier {
    if (!LocalGlassTheme.current) return this
    val top = if (isFirst) OuterCorner else InnerCorner
    val bottom = if (isLast) OuterCorner else InnerCorner
    return this
        .padding(
            start = 16.dp,
            end = 16.dp,
            top = if (isFirst) 4.dp else 1.5.dp,
            bottom = if (isLast) 4.dp else 1.5.dp,
        )
        .glassCard(RoundedCornerShape(top, top, bottom, bottom))
}

/** A loose bubble for a row in a sheet or a list. */
@Composable
fun Modifier.glassBubble(shape: Shape = RoundedCornerShape(18.dp)): Modifier {
    return this
        .padding(horizontal = 16.dp, vertical = 3.dp)
        .glassCard(shape)
}

/** Round tinted plate behind an icon. */
@Composable
fun GlassIconChip(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Tabs in one glass pill. The filled bubble follows the finger.
 *
 * @param position index of the visible page plus how far it is scrolled to the next one.
 */
@Composable
fun GlassTabRow(
    count: Int,
    selectedIndex: Int,
    position: () -> Float,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tab: @Composable (Int) -> Unit,
) {
    val indicator = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassCard(CircleShape)
            .padding(4.dp)
            .height(40.dp)
            .drawBehind {
                val width = size.width / count
                val start = position().coerceIn(0f, count - 1f) * width
                drawRoundRect(
                    color = indicator,
                    topLeft = Offset(
                        x = if (layoutDirection == LayoutDirection.Ltr) start else size.width - start - width,
                        y = 0f,
                    ),
                    size = Size(width, size.height),
                    cornerRadius = CornerRadius(size.height / 2),
                )
            }
            .selectableGroup(),
    ) {
        repeat(count) { index ->
            val selected = index == selectedIndex
            val color by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                label = "glassTabText",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) })
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides color) {
                    ProvideTextStyle(MaterialTheme.typography.labelLarge) { tab(index) }
                }
            }
        }
    }
}

private val OuterCorner = 24.dp
private val InnerCorner = 6.dp
