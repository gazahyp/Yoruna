package eu.kanade.tachiyomi.ui.journal

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Close
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.FilterChip
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen

/** All comics by the status that the user gave them. */
class StatusScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val graph = LocalContext.current.appGraph
        var selected by rememberSaveable { mutableStateOf(ReadingStatus.Reading) }
        val statuses by remember { graph.readingStatuses.changes() }.collectAsState(null)
        val comics by produceState<List<Pair<Manga, ReadingStatus>>?>(null, statuses) {
            value = statuses?.let { all ->
                withContext(Dispatchers.IO) {
                    all.mapNotNull { (key, status) ->
                        val source = key.substringBefore('|').toLongOrNull() ?: return@mapNotNull null
                        graph.getMangaByUrlAndSourceId.await(key.substringAfter('|'), source)?.let { it to status }
                    }.sortedBy { it.first.title.lowercase() }
                }
            }
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.own_status_title),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            Column(modifier = Modifier.padding(top = contentPadding.calculateTopPadding())) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReadingStatus.entries.forEach { status ->
                        val count = comics.orEmpty().count { it.second == status }
                        FilterChip(
                            selected = selected == status,
                            onClick = { selected = status },
                            label = { Text("${stringResource(status.title)} ($count)") },
                        )
                    }
                }
                val shown = comics?.filter { it.second == selected }?.map { it.first }
                when {
                    shown == null -> LoadingScreen()
                    shown.isEmpty() -> EmptyScreen(MR.strings.own_status_empty)
                    else -> LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 8.dp,
                            end = 16.dp,
                            bottom = contentPadding.calculateBottomPadding() + 16.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(shown, key = { it.id }) { manga ->
                            ComicRow(
                                cover = manga.asMangaCover(),
                                title = manga.title,
                                details = listOfNotNull(manga.author?.takeIf { it.isNotBlank() }),
                                onClick = { navigator.push(MangaScreen(manga.id)) },
                                modifier = Modifier.animateItem(),
                            ) {
                                IconButton(onClick = { graph.readingStatuses.set(manga, null) }) {
                                    Icon(MaterialSymbols.Rounded.Close, stringResource(MR.strings.own_status_remove))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
