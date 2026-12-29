package eu.kanade.tachiyomi.ui.journal

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.hippo.unifile.UniFile
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.social.Loaded
import eu.kanade.tachiyomi.ui.social.rememberLoaded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.app.di.AppGraph
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Delete
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.source.local.isLocal

/** The downloads of the library, with the largest comics first. */
class StorageScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val graph = context.appGraph
        val scope = rememberCoroutineScope()
        var deleted by remember { mutableStateOf(emptySet<Long>()) }
        var asked by remember { mutableStateOf<Item?>(null) }
        val loaded by rememberLoaded { withContext(Dispatchers.IO) { loadComics(graph) } }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.storage_title),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            val items = when (val state = loaded) {
                Loaded.Loading -> return@Scaffold LoadingScreen()
                Loaded.Failed -> return@Scaffold EmptyScreen(MR.strings.internal_error)
                is Loaded.Ready -> state.value.filterNot { it.manga.id in deleted }
            }
            if (items.isEmpty()) return@Scaffold EmptyScreen(MR.strings.storage_empty)

            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = contentPadding.calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Heading(
                        stringResource(
                            MR.strings.storage_total,
                            Formatter.formatFileSize(context, items.sumOf { it.bytes }),
                        ),
                    )
                }
                items(items, key = { it.manga.id }) { item ->
                    ComicRow(
                        cover = item.manga.asMangaCover(),
                        title = item.manga.title,
                        details = listOf(Formatter.formatFileSize(context, item.bytes), chaptersText(item.chapters)),
                        onClick = { navigator.push(MangaScreen(item.manga.id)) },
                        modifier = Modifier.animateItem(),
                    ) {
                        IconButton(onClick = { asked = item }) {
                            Icon(MaterialSymbols.Rounded.Delete, stringResource(MR.strings.action_delete))
                        }
                    }
                }
            }
        }

        asked?.let { item ->
            AlertDialog(
                onDismissRequest = { asked = null },
                title = { Text(stringResource(MR.strings.storage_delete_title)) },
                text = {
                    Text(
                        stringResource(
                            MR.strings.storage_delete_info,
                            item.manga.title,
                            Formatter.formatFileSize(context, item.bytes),
                        ),
                    )
                },
                dismissButton = {
                    TextButton(onClick = { asked = null }) { Text(stringResource(MR.strings.action_cancel)) }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            asked = null
                            scope.launch {
                                graph.downloadManager.deleteManga(
                                    item.manga,
                                    graph.sourceManager.getOrStub(item.manga.source),
                                )
                                deleted = deleted + item.manga.id
                            }
                        },
                    ) { Text(stringResource(MR.strings.action_delete)) }
                },
            )
        }
    }

    private suspend fun loadComics(graph: AppGraph): List<Item> = coroutineScope {
        val comics = graph.getLibraryManga.await().map { it.manga }.distinctBy { it.id }.filterNot { it.isLocal() }
        val counts = graph.downloadManager.getDownloadCounts(comics)
        val reading = Dispatchers.IO.limitedParallelism(4)
        comics.filter { (counts[it.id] ?: 0) > 0 }
            .map { manga ->
                async(reading) {
                    val folder = graph.downloadProvider
                        .findMangaDir(manga.title, graph.sourceManager.getOrStub(manga.source))
                    Item(manga, folder?.bytes() ?: 0, counts.getValue(manga.id))
                }
            }
            .awaitAll()
            .sortedByDescending { it.bytes }
    }

    private fun UniFile.bytes(): Long {
        return if (isDirectory) listFiles().orEmpty().sumOf { it.bytes() } else length().coerceAtLeast(0)
    }

    private class Item(val manga: Manga, val bytes: Long, val chapters: Int)
}
