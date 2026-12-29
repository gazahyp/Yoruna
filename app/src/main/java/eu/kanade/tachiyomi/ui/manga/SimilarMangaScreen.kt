package eu.kanade.tachiyomi.ui.manga

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.browse.components.MangaItem
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.social.Loaded
import eu.kanade.tachiyomi.ui.social.rememberLoaded
import mihon.app.di.appGraph
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.plus

/** All comics that look like the one with this [title]. */
class SimilarMangaScreen(private val title: String, private val ids: List<Long>) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val loaded by rememberLoaded(ids) { ids.mapNotNull { context.appGraph.getManga.await(it) } }
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.similar_manga),
                    subtitle = stringResource(MR.strings.similar_manga_count, ids.size, title),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            val comics = when (val state = loaded) {
                Loaded.Loading -> return@Scaffold LoadingScreen()
                Loaded.Failed -> return@Scaffold EmptyScreen(MR.strings.no_results_found)
                is Loaded.Ready -> state.value
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 104.dp),
                contentPadding = contentPadding + PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(comics, key = { it.id }) { manga ->
                    val open = { navigator.push(MangaScreen(manga.id, true)) }
                    MangaItem(
                        title = manga.title,
                        cover = manga.asMangaCover(),
                        isFavorite = manga.favorite,
                        onClick = open,
                        onLongClick = open,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
