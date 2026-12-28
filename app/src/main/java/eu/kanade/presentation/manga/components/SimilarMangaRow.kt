package eu.kanade.presentation.manga.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.browse.components.GlobalSearchCardRow
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

/**
 * @param similar null while they load. The row keeps its place then, so the chapters do not jump away under a finger.
 */
@Composable
fun SimilarMangaRow(
    similar: List<Manga>?,
    onClick: (Manga) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (similar != null && similar.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(MR.strings.similar_manga),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(
                start = MaterialTheme.padding.medium,
                end = MaterialTheme.padding.medium,
                top = MaterialTheme.padding.small,
            ),
        )
        if (similar == null) {
            Placeholder()
        } else {
            GlobalSearchCardRow(
                titles = similar,
                getManga = { rememberUpdatedState(it) },
                onClick = onClick,
                onLongClick = onClick,
            )
        }
    }
}

@Composable
private fun Placeholder() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(208.dp)
            .clipToBounds()
            .padding(MaterialTheme.padding.small)
            .wrapContentWidth(align = Alignment.Start, unbounded = true),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
    ) {
        repeat(6) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .padding(4.dp)
                    .aspectRatio(2f / 3f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.medium),
            )
        }
    }
}
