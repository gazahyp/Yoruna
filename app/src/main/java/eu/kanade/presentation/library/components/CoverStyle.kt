package eu.kanade.presentation.library.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import tachiyomi.domain.library.model.CoverShape
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.presentation.core.util.collectAsState

/** How the user wants covers to look in every grid and list. */
@Immutable
data class CoverStyle(
    val ratio: Float = CoverShape.BOOK.ratio,
    val corner: Dp = 18.dp,
    val spacing: Dp = 12.dp,
) {
    val shape: Shape = RoundedCornerShape(corner)
}

val LocalCoverStyle = compositionLocalOf { CoverStyle() }

@Composable
fun ProvideCoverStyle(preferences: LibraryPreferences, content: @Composable () -> Unit) {
    val shape by preferences.coverShape.collectAsState()
    val corner by preferences.coverCorner.collectAsState()
    val spacing by preferences.coverSpacing.collectAsState()
    val style = remember(shape, corner, spacing) {
        CoverStyle(ratio = shape.ratio, corner = corner.dp, spacing = spacing.dp)
    }
    CompositionLocalProvider(LocalCoverStyle provides style, content = content)
}
