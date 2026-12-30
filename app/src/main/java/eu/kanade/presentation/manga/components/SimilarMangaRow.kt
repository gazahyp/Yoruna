package eu.kanade.presentation.manga.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.browse.components.MangaItem
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

/**
 * As many covers as fit next to each other. The others are on a page of their own.
 *
 * @param similar null while they load. The row keeps its place then, so the chapters do not jump away under a finger.
 */
@Composable
fun SimilarMangaRow(
    similar: List<Manga>?,
    onClick: (Manga) -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (similar != null && similar.isEmpty()) return

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val count = similarCount(maxWidth)
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(start = MaterialTheme.padding.medium, end = MaterialTheme.padding.small),
            ) {
                Text(
                    text = stringResource(MR.strings.similar_manga),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (similar != null && similar.size > count) {
                    TextButton(onClick = onMoreClick) { Text(stringResource(MR.strings.label_more)) }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 208.dp)
                    // With the 4 dp around each cover they start and end where the title and the cards do
                    .padding(horizontal = 12.dp),
            ) {
                repeat(count) { index ->
                    val manga = similar?.getOrNull(index)
                    when {
                        similar == null -> Placeholder(Modifier.weight(1f))
                        manga == null -> Spacer(Modifier.weight(1f))
                        else -> MangaItem(
                            title = manga.title,
                            cover = manga.asMangaCover(),
                            isFavorite = manga.favorite,
                            onClick = { onClick(manga) },
                            onLongClick = { onClick(manga) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/** How many covers of a good size fit in [width]. */
internal fun similarCount(width: Dp): Int = ((width - 12.dp) / 100.dp).toInt().coerceIn(3, 8)

@Composable
private fun Placeholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(4.dp)
            .aspectRatio(2f / 3f)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.medium),
    )
}
