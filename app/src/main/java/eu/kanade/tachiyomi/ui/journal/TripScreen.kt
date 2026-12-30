package eu.kanade.tachiyomi.ui.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.download.DownloadQueueScreen
import eu.kanade.tachiyomi.ui.social.Loaded
import eu.kanade.tachiyomi.ui.social.rememberLoaded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.app.di.AppGraph
import mihon.app.di.appGraph
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.FilterChip
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.source.local.isLocal

/** Downloads enough to read for a whole trip. */
class TripScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val graph = LocalContext.current.appGraph
        val scope = rememberCoroutineScope()
        var hours by rememberSaveable { mutableIntStateOf(3) }
        // Null until the user changes something
        var chosen by remember { mutableStateOf<Set<Long>?>(null) }
        var isBusy by remember { mutableStateOf(false) }
        val loaded by rememberLoaded { withContext(Dispatchers.IO) { loadComics(graph) } }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.trip_title),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            val items = when (val state = loaded) {
                Loaded.Loading -> return@Scaffold LoadingScreen()
                Loaded.Failed -> return@Scaffold EmptyScreen(MR.strings.internal_error)
                is Loaded.Ready -> state.value
            }
            if (items.isEmpty()) return@Scaffold EmptyScreen(MR.strings.trip_empty)

            val selected = chosen ?: items.take(DEFAULT_COMICS).map { it.manga.id }.toSet()
            val comics = items.filter { it.manga.id in selected }.map { it.plan }
            val plan = TripPlan.of(comics, hours * HOUR)
            val count = plan.values.sumOf { it.size }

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
                    Heading(stringResource(MR.strings.trip_length))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LENGTHS.forEach {
                            FilterChip(
                                selected = hours == it,
                                onClick = { hours = it },
                                label = { Text(durationText(it * HOUR)) },
                            )
                        }
                    }
                }
                item { Heading(stringResource(MR.strings.trip_comics)) }
                items(items, key = { it.manga.id }) { item ->
                    val id = item.manga.id
                    val toggle = { chosen = if (id in selected) selected - id else selected + id }
                    ComicRow(
                        cover = item.manga.asMangaCover(),
                        title = item.manga.title,
                        details = listOfNotNull(
                            item.plan.ready.takeIf { it > 0 }
                                ?.let { stringResource(MR.strings.trip_ready, chaptersText(it)) },
                            plan[id]?.size?.takeIf { it > 0 }
                                ?.let { stringResource(MR.strings.trip_missing, chaptersText(it)) },
                        ),
                        onClick = toggle,
                    ) {
                        Checkbox(checked = id in selected, onCheckedChange = { toggle() })
                    }
                }
                if (comics.isNotEmpty()) {
                    item {
                        val millis = TripPlan.millis(comics, plan)
                        Info(
                            stringResource(
                                if (millis < hours * HOUR) MR.strings.trip_not_enough else MR.strings.trip_enough,
                                durationText(millis),
                            ),
                        )
                    }
                }
                item {
                    Button(
                        enabled = count > 0 && !isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            isBusy = true
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    items.forEach { item ->
                                        val ids = plan[item.manga.id].orEmpty().toSet()
                                        val chapters = item.chapters.filter { it.id in ids }
                                        if (chapters.isNotEmpty()) {
                                            graph.downloadManager.downloadChapters(item.manga, chapters)
                                        }
                                    }
                                    // Also when older downloads were waiting in the queue
                                    graph.downloadManager.startDownloads()
                                }
                                navigator.replace(DownloadQueueScreen)
                            }
                        },
                    ) {
                        Text(
                            if (count > 0) {
                                stringResource(MR.strings.trip_download, chaptersText(count))
                            } else {
                                stringResource(MR.strings.trip_nothing_missing)
                            },
                        )
                    }
                }
            }
        }
    }

    private suspend fun loadComics(graph: AppGraph): List<Item> {
        val pace = graph.readingPace.ofAll()
        val statuses = graph.readingStatuses.get()
        return graph.categoryLock.visible(graph.getLibraryManga.await()) { it.id }.distinctBy { it.id }
            .filter { it.hasStarted && it.unreadCount > 0 && !it.manga.isLocal() }
            .filter { (statuses[ReadingStatuses.keyOf(it.manga)] ?: ReadingStatus.Reading) == ReadingStatus.Reading }
            .sortedByDescending { it.lastRead }
            .take(MOST_COMICS)
            .map { entry ->
                val chapters = graph.getNextChapters.await(entry.id)
                    .distinctBy { if (it.isRecognizedNumber) it.chapterNumber else "id${it.id}" }
                    .take(MOST_CHAPTERS)
                val downloaded = graph.downloadManager.getDownloadedChapterIds(chapters, entry.manga)
                Item(
                    manga = entry.manga,
                    chapters = chapters,
                    plan = TripPlan.Comic(
                        mangaId = entry.id,
                        chapterMillis = pace.ofChapter(entry.id),
                        ready = chapters.count { it.id in downloaded },
                        missing = chapters.map { it.id }.filterNot { it in downloaded },
                    ),
                )
            }
    }

    private class Item(val manga: Manga, val chapters: List<Chapter>, val plan: TripPlan.Comic)

    private companion object {
        val LENGTHS = listOf(1, 3, 6, 12)
        const val HOUR = 60 * 60_000L
        const val DEFAULT_COMICS = 3
        const val MOST_COMICS = 8
        const val MOST_CHAPTERS = 60
    }
}
