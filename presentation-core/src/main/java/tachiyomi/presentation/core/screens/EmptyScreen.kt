package tachiyomi.presentation.core.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import dev.icerock.moko.resources.StringResource
import tachiyomi.presentation.core.components.ActionButton
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

data class EmptyScreenAction(
    val stringRes: StringResource,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
fun EmptyScreen(
    stringRes: StringResource,
    modifier: Modifier = Modifier,
    actions: List<EmptyScreenAction>? = null,
) {
    EmptyScreen(
        message = stringResource(stringRes),
        modifier = modifier,
        actions = actions,
    )
}

@Composable
fun EmptyScreen(
    message: String,
    modifier: Modifier = Modifier,
    actions: List<EmptyScreenAction>? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NightSky(modifier = Modifier.size(136.dp))

        Text(
            text = message,
            modifier = Modifier
                .padding(top = 16.dp)
                .widthIn(max = 320.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        if (!actions.isNullOrEmpty()) {
            Row(
                modifier = Modifier
                    .padding(top = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
            ) {
                actions.fastForEach {
                    ActionButton(
                        modifier = Modifier.weight(1f),
                        title = stringResource(it.stringRes),
                        icon = it.icon,
                        onClick = it.onClick,
                    )
                }
            }
        }
    }
}

/** A glass moon between stars, in the colors of the theme. */
@Composable
private fun NightSky(modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    Canvas(modifier = modifier) {
        val unit = size.minDimension
        drawCircle(
            brush = Brush.radialGradient(listOf(primary.copy(alpha = 0.28f), Color.Transparent)),
            radius = unit / 2,
        )

        val moonCenter = center + Offset(-0.02f * unit, 0.02f * unit)
        val full = Path().apply { addOval(Rect(moonCenter, 0.26f * unit)) }
        val shadow = Path().apply {
            addOval(Rect(moonCenter + Offset(0.13f * unit, -0.09f * unit), 0.22f * unit))
        }
        val moon = Path().apply { op(full, shadow, PathOperation.Difference) }
        drawPath(
            path = moon,
            brush = Brush.linearGradient(
                colors = listOf(primary, tertiary),
                start = Offset(0.2f * unit, 0.2f * unit),
                end = Offset(0.75f * unit, 0.8f * unit),
            ),
        )
        drawPath(moon, Color.White.copy(alpha = 0.35f), style = Stroke(width = 1.dp.toPx()))

        star(Offset(0.64f * unit, 0.36f * unit), 0.075f * unit, tertiary)
        star(Offset(0.80f * unit, 0.56f * unit), 0.045f * unit, primary)
        star(Offset(0.20f * unit, 0.24f * unit), 0.04f * unit, tertiary)
    }
}

private fun DrawScope.star(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color)
}
