package eu.kanade.tachiyomi.ui.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.ChipRow
import eu.kanade.presentation.components.RowChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.roundedfilled.PlayArrow
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.glass.glassCard
import tachiyomi.presentation.core.i18n.stringResource

/** On the page of a comic: where the user is, how long the rest takes, and their own status of it. */
@Composable
fun ComicJournal(manga: Manga, chapters: List<Chapter>, next: Chapter?, onRead: () -> Unit) {
    if (chapters.isEmpty()) return
    val graph = LocalContext.current.appGraph
    val status by remember(manga.id) { graph.readingStatuses.changes(manga) }.collectAsState(null)
    val chapterMillis by produceState<Long?>(null, manga.id, next?.id) {
        value = withContext(Dispatchers.IO) { graph.readingPace.ofChapter(manga.id) }
    }
    val story by produceState<StorySoFar.Story?>(null, manga.id, next?.id, next?.lastPageRead) {
        value = graph.storySoFar.load(manga)
    }
    var isStoryOpen by remember { mutableStateOf(false) }
    val progress = remember(chapters) { ComicProgress.of(chapters) }
    val positions = remember(chapters) { ComicProgress.positions(chapters) }
    val isAllRead = remember(chapters) { chapters.all { it.read } }
    // A filter can hide what is left, but that does not mean that everything is read
    val current = next ?: remember(chapters) { chapters.filter { !it.read }.minByOrNull { positions.getValue(it.id) } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .glassCard(CardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = current?.name ?: stringResource(MR.strings.journal_all_read),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Detail(
                    stringResource(
                        MR.strings.chapter_position,
                        current?.let { positions[it.id] } ?: progress.total,
                        progress.total,
                    ),
                )
                if (next != null && next.lastPageRead > 0) {
                    Detail(stringResource(MR.strings.bookmark_page_number, (next.lastPageRead + 1).toInt()))
                }
                val millis = chapterMillis
                if (next != null && millis != null && progress.left > 0) {
                    Detail(
                        stringResource(
                            MR.strings.journal_left,
                            chaptersText(progress.left),
                            durationText(progress.left * millis),
                        ),
                    )
                }
            }
            if (next != null || isAllRead) {
                Button(onClick = onRead) {
                    Icon(MaterialSymbols.RoundedFilled.PlayArrow, contentDescription = null)
                    Text(
                        stringResource(
                            when {
                                isAllRead -> MR.strings.action_read_again
                                progress.isStarted -> MR.strings.action_resume
                                else -> MR.strings.action_start
                            },
                        ),
                    )
                }
            }
        }
        LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth())
        ChipRow {
            ReadingStatus.entries.forEach {
                RowChip(
                    text = stringResource(it.title),
                    selected = status == it,
                    onClick = { graph.readingStatuses.set(manga, if (status == it) null else it) },
                )
            }
        }
        if (story != null) {
            TextButton(onClick = { isStoryOpen = true }) { Text(stringResource(MR.strings.story_title)) }
        }
    }

    story?.takeIf { isStoryOpen }?.let {
        StoryDialog(
            story = it,
            onDismissRequest = { isStoryOpen = false },
            onRead = {
                isStoryOpen = false
                // It was just seen here, so the reader doesn't show it again
                graph.storySoFar.takeTurn(manga)
                if (next != null) onRead()
            },
        )
    }
}

@Composable
private fun Detail(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
