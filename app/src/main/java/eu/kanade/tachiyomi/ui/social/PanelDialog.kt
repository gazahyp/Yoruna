package eu.kanade.tachiyomi.ui.social

import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Favorite
import mihon.icons.materialsymbols.rounded.Save
import mihon.icons.materialsymbols.rounded.Share
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ActionButton
import tachiyomi.presentation.core.components.material.FilterChip
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import kotlin.math.abs
import kotlin.math.roundToInt

/** Lets the user choose a part of a page and cover spoilers in it. */
@Composable
fun PanelDialog(
    load: suspend () -> PagePanel,
    onDismissRequest: () -> Unit,
    onShare: (Bitmap) -> Unit,
    onSave: (Bitmap) -> Unit,
    onLike: (Bitmap) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            val loaded by rememberLoaded { withContext(Dispatchers.IO) { load() } }
            Column(modifier = Modifier.systemBarsPadding()) {
                Row(modifier = Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismissRequest) {
                        Icon(MaterialSymbols.Rounded.Close, stringResource(MR.strings.action_close))
                    }
                    Text(
                        text = stringResource(MR.strings.share_panel),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                when (val state = loaded) {
                    Loaded.Loading -> LoadingScreen()
                    Loaded.Failed -> EmptyScreen(MR.strings.decode_image_error)
                    is Loaded.Ready -> PanelEditor(state.value, onShare, onSave, onLike)
                }
            }
        }
    }
}

/** An area in the pixels of the page. */
private data class Area(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top

    operator fun contains(point: Offset) = point.x in left..right && point.y in top..bottom

    fun toRect() = Rect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())

    fun intersect(other: Area): Area? = Area(
        maxOf(left, other.left),
        maxOf(top, other.top),
        minOf(right, other.right),
        minOf(bottom, other.bottom),
    ).takeIf { it.width > 0 && it.height > 0 }
}

@Composable
private fun PanelEditor(
    page: PagePanel,
    onShare: (Bitmap) -> Unit,
    onSave: (Bitmap) -> Unit,
    onLike: (Bitmap) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val images = remember(page) { page.tiles.map { it.top to it.bitmap.asImageBitmap() } }
    var view by remember { mutableStateOf(IntSize.Zero) }
    var scroll by remember { mutableFloatStateOf(0f) }
    var area by remember { mutableStateOf<Area?>(null) }
    val spoilers = remember { mutableStateListOf<Area>() }
    var drawn by remember { mutableStateOf<Area?>(null) }
    var isCovering by remember { mutableStateOf(false) }
    val currentlyCovering by rememberUpdatedState(isCovering)
    val touch = with(LocalDensity.current) { 32.dp.toPx() }
    val accent = MaterialTheme.colorScheme.primary

    // The page fills the width, unless it is short enough to be seen whole
    val scale = if (view == IntSize.Zero) 1f else view.width.toFloat() / page.width
    val maxScroll = (page.height * scale - view.height).coerceAtLeast(0f)
    val currentScale by rememberUpdatedState(scale)
    val currentMaxScroll by rememberUpdatedState(maxScroll)
    LaunchedEffect(view) {
        if (view == IntSize.Zero || area != null) return@LaunchedEffect
        val seen = minOf(view.height / scale, page.height.toFloat())
        area = Area(page.width * 0.1f, seen * 0.15f, page.width * 0.9f, seen * 0.65f)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .onSizeChanged { view = it }
                .pointerInput(page) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val start = area ?: return@awaitEachGesture
                        val pageScale = currentScale
                        fun toPage(point: Offset) = Offset(point.x / pageScale, (point.y + scroll) / pageScale)
                        val first = toPage(down.position)
                        val reach = touch / pageScale
                        val smallest = minOf(reach, page.width / 8f, page.height / 8f).coerceAtLeast(1f)
                        val isLeft = abs(first.x - start.left) < reach
                        val isRight = abs(first.x - start.right) < reach
                        val isTop = abs(first.y - start.top) < reach
                        val isBottom = abs(first.y - start.bottom) < reach
                        val isCorner = !currentlyCovering && (isLeft || isRight) && (isTop || isBottom)
                        val isInside = first in start
                        var moved = 0f
                        val isUp = drag(down.id) { change ->
                            val by = change.positionChange()
                            moved += by.getDistance()
                            change.consume()
                            val point = toPage(change.position)
                            val now = area ?: return@drag
                            when {
                                isCorner -> area = Area(
                                    left = if (isLeft) point.x.coerceIn(0f, now.right - smallest) else now.left,
                                    top = if (isTop) point.y.coerceIn(0f, now.bottom - smallest) else now.top,
                                    right = if (isRight && !isLeft) {
                                        point.x.coerceIn(now.left + smallest, page.width.toFloat())
                                    } else {
                                        now.right
                                    },
                                    bottom = if (isBottom && !isTop) {
                                        point.y.coerceIn(now.top + smallest, page.height.toFloat())
                                    } else {
                                        now.bottom
                                    },
                                )
                                isInside && currentlyCovering -> drawn = Area(
                                    minOf(first.x, point.x),
                                    minOf(first.y, point.y),
                                    maxOf(first.x, point.x),
                                    maxOf(first.y, point.y),
                                ).intersect(now)
                                isInside -> area = now.moved(by.x / pageScale, by.y / pageScale, page)
                                else -> scroll = (scroll - by.y).coerceIn(0f, currentMaxScroll)
                            }
                        }
                        drawn?.let { if (it.width > smallest / 4 && it.height > smallest / 4) spoilers += it }
                        drawn = null
                        if (isUp && !isInside && !isCorner && moved < viewConfiguration.touchSlop) {
                            val x = first.x - (start.left + start.right) / 2
                            val y = first.y - (start.top + start.bottom) / 2
                            area = start.moved(x, y, page)
                        }
                    }
                },
        ) {
            images.forEach { (top, image) ->
                val y = top * scale - scroll
                if (y < size.height && y + image.height * scale > 0) {
                    drawImage(
                        image = image,
                        dstOffset = IntOffset(0, y.roundToInt()),
                        // One more, so that no line shows between two parts
                        dstSize = IntSize(size.width.roundToInt(), (image.height * scale).roundToInt() + 1),
                    )
                }
            }
            (spoilers + listOfNotNull(drawn)).forEach {
                PagePanel.drawSpoiler(
                    drawContext.canvas.nativeCanvas,
                    RectF(it.left * scale, it.top * scale - scroll, it.right * scale, it.bottom * scale - scroll),
                )
            }
            val now = area ?: return@Canvas
            val left = now.left * scale
            val top = now.top * scale - scroll
            val right = now.right * scale
            val bottom = now.bottom * scale - scroll
            val shade = Color.Black.copy(alpha = 0.6f)
            drawRect(shade, Offset.Zero, Size(size.width, top.coerceAtLeast(0f)))
            drawRect(shade, Offset(0f, bottom), Size(size.width, (size.height - bottom).coerceAtLeast(0f)))
            drawRect(shade, Offset(0f, top), Size(left, bottom - top))
            drawRect(shade, Offset(right, top), Size((size.width - right).coerceAtLeast(0f), bottom - top))
            drawRect(accent, Offset(left, top), Size(right - left, bottom - top), style = Stroke(2.dp.toPx()))
            if (!isCovering) {
                for (x in listOf(left, right)) {
                    for (y in listOf(top, bottom)) {
                        drawCircle(Color.White, 10.dp.toPx(), Offset(x, y))
                        drawCircle(accent, 7.dp.toPx(), Offset(x, y))
                    }
                }
            }
        }
        Text(
            text = stringResource(if (isCovering) MR.strings.share_panel_cover_info else MR.strings.share_panel_info),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
        Row(modifier = Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = isCovering,
                onClick = { isCovering = !isCovering },
                label = { Text(stringResource(MR.strings.share_panel_cover)) },
            )
            if (spoilers.isNotEmpty()) {
                TextButton(onClick = { spoilers.removeAt(spoilers.lastIndex) }) {
                    Text(stringResource(MR.strings.action_undo))
                }
            }
        }
        val cut = { use: (Bitmap) -> Unit ->
            val chosen = area
            if (chosen != null) {
                val covered = spoilers.map { it.toRect() }
                scope.launch { use(withContext(Dispatchers.Default) { page.cut(chosen.toRect(), covered) }) }
            }
        }
        Row {
            ActionButton(
                title = stringResource(MR.strings.gallery_add),
                icon = MaterialSymbols.Rounded.Favorite,
                onClick = { cut(onLike) },
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                title = stringResource(MR.strings.action_save),
                icon = MaterialSymbols.Rounded.Save,
                onClick = { cut(onSave) },
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                title = stringResource(MR.strings.action_share),
                icon = MaterialSymbols.Rounded.Share,
                onClick = { cut(onShare) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun Area.moved(x: Float, y: Float, page: PagePanel): Area {
    val byX = x.coerceIn(-left, (page.width - right).coerceAtLeast(-left))
    val byY = y.coerceIn(-top, (page.height - bottom).coerceAtLeast(-top))
    return Area(left + byX, top + byY, right + byX, bottom + byY)
}
