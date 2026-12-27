package eu.kanade.tachiyomi.ui.bookmark

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Delete
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.glass.glassCard
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen

private val CardShape = RoundedCornerShape(22.dp)

/** Everything that was bookmarked: single pages and whole chapters. */
class BookmarksScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()

        val viewModel = metroViewModel<BookmarksViewModel>()
        val pages by viewModel.pages.collectAsState()
        val chapters by viewModel.chapters.collectAsState()
        var showChapters by rememberSaveable { mutableStateOf(false) }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.label_bookmarks),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            Column(modifier = Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    listOf(MR.strings.bookmarked_pages, MR.strings.bookmarked_chapters)
                        .forEachIndexed { index, title ->
                            SegmentedButton(
                                selected = showChapters == (index == 1),
                                onClick = { showChapters = index == 1 },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                            ) {
                                Text(stringResource(title))
                            }
                        }
                }
                val listPadding = PaddingValues(
                    start = 16.dp,
                    top = 8.dp,
                    end = 16.dp,
                    bottom = contentPadding.calculateBottomPadding() + 16.dp,
                )
                if (showChapters) {
                    ChapterList(
                        items = chapters,
                        contentPadding = listPadding,
                        onClick = {
                            context.startActivity(
                                ReaderActivity.newIntent(context, it.chapter.mangaId, it.chapter.id),
                            )
                        },
                    )
                } else {
                    PageGrid(
                        items = pages,
                        contentPadding = listPadding,
                        onClick = { item ->
                            scope.launch {
                                val chapter = viewModel.findChapter(item.bookmark)
                                if (chapter == null) {
                                    context.toast(MR.strings.page_bookmark_not_found)
                                } else {
                                    context.startActivity(
                                        ReaderActivity.newIntent(
                                            context,
                                            chapter.mangaId,
                                            chapter.id,
                                            item.bookmark.page,
                                        ),
                                    )
                                }
                            }
                        },
                        onRemove = { viewModel.remove(it.bookmark) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PageGrid(
    items: List<BookmarksViewModel.PageItem>?,
    contentPadding: PaddingValues,
    onClick: (BookmarksViewModel.PageItem) -> Unit,
    onRemove: (BookmarksViewModel.PageItem) -> Unit,
) {
    when {
        items == null -> LoadingScreen()
        items.isEmpty() -> EmptyScreen(MR.strings.bookmarked_pages_empty)
        else -> LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 150.dp),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.bookmark.key }) { item ->
                Column(
                    modifier = Modifier
                        .animateItem()
                        .glassCard(CardShape)
                        .clip(CardShape)
                        .clickable { onClick(item) },
                ) {
                    AsyncImage(
                        model = item.image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(3f / 4f)
                            .clip(CardShape),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f).padding(start = 12.dp, top = 8.dp, bottom = 10.dp)) {
                            ItemTitle(item.bookmark.title)
                            ItemDetail(item.bookmark.chapterName)
                            ItemDetail(stringResource(MR.strings.bookmark_page_number, item.bookmark.page + 1))
                        }
                        IconButton(onClick = { onRemove(item) }) {
                            Icon(
                                MaterialSymbols.Rounded.Delete,
                                contentDescription = stringResource(MR.strings.action_remove_page_bookmark),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterList(
    items: List<BookmarksViewModel.ChapterItem>?,
    contentPadding: PaddingValues,
    onClick: (BookmarksViewModel.ChapterItem) -> Unit,
) {
    when {
        items == null -> LoadingScreen()
        items.isEmpty() -> EmptyScreen(MR.strings.bookmarked_chapters_empty)
        else -> LazyColumn(
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items, key = { it.chapter.id }) { item ->
                Row(
                    modifier = Modifier
                        .animateItem()
                        .fillMaxWidth()
                        .glassCard(CardShape)
                        .clip(CardShape)
                        .clickable { onClick(item) }
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.height(72.dp)) {
                        MangaCover.Book(data = item.cover)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        ItemTitle(item.title)
                        ItemDetail(item.chapter.name)
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemTitle(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ItemDetail(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
