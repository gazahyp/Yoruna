package eu.kanade.tachiyomi.ui.bookmark

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import eu.kanade.tachiyomi.ui.journal.GalleryItem
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Book
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Delete
import mihon.icons.materialsymbols.rounded.Save
import mihon.icons.materialsymbols.rounded.Share
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.glass.glassCard
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import java.io.File
import java.io.IOException

/** The pictures of [eu.kanade.tachiyomi.ui.journal.PanelGallery]. A tap shows one on the whole screen. */
@Composable
internal fun GalleryGrid(
    items: List<GalleryItem>?,
    contentPadding: PaddingValues,
    fileOf: (GalleryItem) -> File,
    onOpen: (GalleryItem) -> Unit,
    onRemove: (GalleryItem) -> Unit,
) {
    if (items == null) return LoadingScreen()
    if (items.isEmpty()) return EmptyScreen(MR.strings.gallery_empty)

    var shown by remember { mutableStateOf<String?>(null) }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(items, key = { it.id }) { item ->
            Column(
                modifier = Modifier
                    .animateItem()
                    .glassCard(CardShape)
                    .clip(CardShape)
                    .clickable { shown = item.id },
            ) {
                AsyncImage(
                    model = fileOf(item),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(CardShape),
                )
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    ItemTitle(item.place.title)
                    ItemDetail(item.place.chapterName)
                }
            }
        }
    }

    val index = items.indexOfFirst { it.id == shown }
    if (index >= 0) {
        GalleryViewer(
            items = items,
            start = index,
            fileOf = fileOf,
            onDismissRequest = { shown = null },
            onOpen = {
                shown = null
                onOpen(it)
            },
            onRemove = {
                shown = null
                onRemove(it)
            },
        )
    }
}

@Composable
private fun GalleryViewer(
    items: List<GalleryItem>,
    start: Int,
    fileOf: (GalleryItem) -> File,
    onDismissRequest: () -> Unit,
    onOpen: (GalleryItem) -> Unit,
    onRemove: (GalleryItem) -> Unit,
) {
    val context = LocalContext.current
    val cards = context.appGraph.shareCards
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = start) { items.size }
    val item = items.getOrNull(pager.currentPage) ?: return
    val withPicture = { action: suspend (android.graphics.Bitmap, String) -> Unit ->
        scope.launch {
            try {
                val picture = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(fileOf(item).path) }
                    ?: throw IOException("Could not read the picture")
                action(picture, "${item.place.title} ${item.id}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e)
                context.toast(MR.strings.error_saving_picture)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(modifier = Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ViewerButton(MaterialSymbols.Rounded.Close, stringResource(MR.strings.action_close), onDismissRequest)
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(
                        text = item.place.title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.place.chapterName,
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalPager(state = pager, key = { items[it].id }, modifier = Modifier.weight(1f)) { page ->
                AsyncImage(
                    model = fileOf(items[page]),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ViewerButton(MaterialSymbols.Rounded.Book, stringResource(MR.strings.gallery_open)) { onOpen(item) }
                ViewerButton(MaterialSymbols.Rounded.Share, stringResource(MR.strings.action_share)) {
                    withPicture { picture, name -> context.startActivity(cards.share(picture, name)) }
                }
                ViewerButton(MaterialSymbols.Rounded.Save, stringResource(MR.strings.action_save)) {
                    withPicture { picture, name ->
                        cards.save(picture, name)
                        context.toast(MR.strings.picture_saved)
                    }
                }
                ViewerButton(MaterialSymbols.Rounded.Delete, stringResource(MR.strings.action_delete)) {
                    onRemove(item)
                }
            }
        }
    }
}

@Composable
private fun ViewerButton(icon: ImageVector, title: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, contentDescription = title, tint = Color.White) }
}
