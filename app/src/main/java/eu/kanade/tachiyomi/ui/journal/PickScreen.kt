package eu.kanade.tachiyomi.ui.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.social.Loaded
import eu.kanade.tachiyomi.ui.social.rememberLoaded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.FilterChip
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.random.Random

/** Chooses for a user who has too many comics to decide. */
class PickScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val graph = context.appGraph
        val scope = rememberCoroutineScope()
        var mood by rememberSaveable { mutableStateOf(Mood.Any) }
        // Zero is as long as the user wants
        var minutes by rememberSaveable { mutableIntStateOf(30) }
        var seed by rememberSaveable { mutableIntStateOf(Random.nextInt()) }

        val loaded by rememberLoaded {
            withContext(Dispatchers.IO) {
                val pace = graph.readingPace.ofAll()
                val statuses = graph.readingStatuses.get()
                graph.categoryLock.visible(graph.getLibraryManga.await()) { it.id }.distinctBy { it.id }
                    .filter {
                        (statuses[ReadingStatuses.keyOf(it.manga)] ?: ReadingStatus.Reading) ==
                            ReadingStatus.Reading
                    }
                    .map {
                        ReadingPicker.Candidate(
                            item = it.manga,
                            genres = it.manga.genre,
                            unread = it.unreadCount,
                            hasStarted = it.hasStarted,
                            chapterMillis = pace.ofChapter(it.id),
                        )
                    }
            }
        }
        val read = { manga: Manga ->
            scope.launch {
                val chapter = withContext(Dispatchers.IO) { graph.getNextChapters.await(manga.id).firstOrNull() }
                if (chapter != null) context.startActivity(ReaderActivity.newIntent(context, manga.id, chapter.id))
            }
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.pick_title),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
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
                    Heading(stringResource(MR.strings.pick_mood))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Mood.entries.forEach {
                            FilterChip(
                                selected = mood == it,
                                onClick = { mood = it },
                                label = { Text(stringResource(it.title)) },
                            )
                        }
                    }
                }
                item {
                    Heading(stringResource(MR.strings.pick_time))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TIMES.forEach {
                            FilterChip(
                                selected = minutes == it,
                                onClick = { minutes = it },
                                label = {
                                    Text(
                                        if (it == 0) {
                                            stringResource(MR.strings.pick_time_free)
                                        } else {
                                            durationText(it * 60_000L)
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
                when (val state = loaded) {
                    Loaded.Loading -> item { CircularProgressIndicator(modifier = Modifier.padding(24.dp)) }
                    Loaded.Failed -> item { Info(stringResource(MR.strings.internal_error)) }
                    is Loaded.Ready -> {
                        val picks = ReadingPicker.pick(state.value, mood, minutes.takeIf { it > 0 }, Random(seed))
                        if (picks.isEmpty()) {
                            item {
                                Info(
                                    stringResource(
                                        if (state.value.any { it.unread > 0 }) {
                                            MR.strings.pick_none
                                        } else {
                                            MR.strings.pick_nothing_unread
                                        },
                                    ),
                                )
                            }
                        }
                        items(picks, key = { it.item.id }) { pick ->
                            ComicRow(
                                cover = pick.item.asMangaCover(),
                                title = pick.item.title,
                                details = listOfNotNull(
                                    stringResource(
                                        MR.strings.chapters_and_time,
                                        chaptersText(pick.chapters),
                                        durationText(pick.minutes * 60_000L),
                                    ),
                                    pick.item.genre.orEmpty().filter { ':' !in it }.take(3).joinToString()
                                        .takeIf { it.isNotBlank() },
                                ),
                                onClick = { navigator.push(MangaScreen(pick.item.id)) },
                                modifier = Modifier.animateItem(),
                            ) {
                                Button(onClick = { read(pick.item) }) { Text(stringResource(MR.strings.pick_read)) }
                            }
                        }
                        if (picks.isNotEmpty()) {
                            item {
                                OutlinedButton(onClick = {
                                    seed = Random.nextInt()
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(MR.strings.pick_again))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private companion object {
        val TIMES = listOf(10, 30, 60, 0)
    }
}

@Composable
internal fun Heading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

@Composable
internal fun Info(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 16.dp),
    )
}
