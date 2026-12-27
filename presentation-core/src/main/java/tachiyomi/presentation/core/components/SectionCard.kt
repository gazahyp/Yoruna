package tachiyomi.presentation.core.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import tachiyomi.presentation.core.components.glass.LocalGlassTheme
import tachiyomi.presentation.core.components.glass.glassCardColor
import tachiyomi.presentation.core.components.glass.glassEdge
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun LazyItemScope.SectionCard(
    titleRes: StringResource? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (titleRes != null) {
        Text(
            modifier = Modifier.padding(horizontal = MaterialTheme.padding.extraLarge),
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleSmall,
        )
    }

    val isGlass = LocalGlassTheme.current
    val shape = MaterialTheme.shapes.extraLarge
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = MaterialTheme.padding.medium,
                vertical = MaterialTheme.padding.small,
            )
            .then(if (isGlass) Modifier.glassEdge(shape) else Modifier),
        shape = shape,
        colors = if (isGlass) {
            CardDefaults.elevatedCardColors(
                containerColor = glassCardColor(),
                contentColor = MaterialTheme.colorScheme.onSurface,
            )
        } else {
            CardDefaults.elevatedCardColors()
        },
        elevation = if (isGlass) CardDefaults.cardElevation(0.dp) else CardDefaults.elevatedCardElevation(),
    ) {
        Column(modifier = Modifier.padding(MaterialTheme.padding.medium)) {
            content()
        }
    }
}
