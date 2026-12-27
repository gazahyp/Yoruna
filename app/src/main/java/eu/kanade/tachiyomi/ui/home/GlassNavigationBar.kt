package eu.kanade.tachiyomi.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import tachiyomi.presentation.core.components.glass.GlassSource
import tachiyomi.presentation.core.components.glass.LocalBottomBarPadding
import tachiyomi.presentation.core.components.glass.glassEdge
import tachiyomi.presentation.core.components.glass.glassPanel
import tachiyomi.presentation.core.components.glass.glassSource

private val BarHeight = 64.dp
private val BarMargin = 12.dp

/** Extra width of the selected item, which also shows its title, compared to the others. */
private const val SELECTED_EXTRA_WEIGHT = 1.35f

/** Shows [content] on the whole screen with a glass navigation bar that floats above it. */
@Composable
internal fun GlassHomeLayout(
    source: GlassSource,
    showBar: Boolean,
    selectedIndex: Int,
    itemCount: Int,
    items: @Composable RowScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalBottomBarPadding provides if (showBar) BarHeight + BarMargin * 2 else 0.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassSource(source),
            ) {
                content()
            }
        }

        AnimatedVisibility(
            visible = showBar,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically(
                spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
            ) { it },
            exit = fadeOut() + slideOutVertically { it },
        ) {
            val position by animateFloatAsState(
                targetValue = selectedIndex.toFloat(),
                animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow),
                label = "navigationPill",
            )
            val pillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
            Row(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(BarMargin)
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .height(BarHeight)
                    .glassPanel(source = source, shape = CircleShape)
                    .glassEdge(CircleShape)
                    .drawBehind {
                        val inset = 6.dp.toPx()
                        val unit = (size.width - inset * 2) / (itemCount + SELECTED_EXTRA_WEIGHT)
                        val pillWidth = unit * (1 + SELECTED_EXTRA_WEIGHT)
                        val column = if (layoutDirection == LayoutDirection.Rtl) {
                            itemCount - 1 - position
                        } else {
                            position
                        }
                        val height = size.height - inset * 2
                        drawRoundRect(
                            color = pillColor,
                            topLeft = Offset(inset + column * unit, inset),
                            size = Size(pillWidth, height),
                            cornerRadius = CornerRadius(height / 2),
                        )
                    }
                    .padding(horizontal = 6.dp)
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
                content = items,
            )
        }
    }
}

@Composable
internal fun RowScope.GlassNavigationItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: Painter,
    title: String,
    badge: (@Composable () -> Unit)?,
) {
    val color by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "navigationItemColor",
    )
    val expansion by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        // Same spring as the pill, so both stay together
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow),
        label = "navigationItemExpansion",
    )
    Row(
        modifier = Modifier
            .weight((1f + SELECTED_EXTRA_WEIGHT * expansion).coerceAtLeast(0.5f))
            .height(BarHeight)
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                // The moving pill already answers the tap
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BadgedBox(badge = { badge?.invoke() }) {
            Icon(
                painter = icon,
                contentDescription = title.takeIf { !selected },
                tint = color,
                modifier = Modifier.graphicsLayer {
                    val scale = 1f + 0.08f * expansion
                    scaleX = scale
                    scaleY = scale
                },
            )
        }
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn() + expandHorizontally(),
            exit = fadeOut() + shrinkHorizontally(),
        ) {
            Text(
                text = title,
                modifier = Modifier.padding(start = 8.dp),
                color = color,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
