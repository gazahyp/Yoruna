package eu.kanade.presentation.library.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.ui.library.ContinueReadingViewModel
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.roundedfilled.PlayArrow
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.glass.bouncyPress
import tachiyomi.presentation.core.components.glass.glassBlur
import tachiyomi.presentation.core.components.glass.glassEdge
import tachiyomi.presentation.core.i18n.stringResource

private val HeroHeight = 184.dp
private val HeroShape = RoundedCornerShape(30.dp)
private val HeroShade = Color(0xFF060B1F)

/** Swipeable cards with the titles that were read last. */
@Composable
internal fun ContinueReadingHero(
    items: List<ContinueReadingViewModel.Item>,
    onClickRead: (ContinueReadingViewModel.Item) -> Unit,
    onClickCover: (ContinueReadingViewModel.Item) -> Unit,
) {
    val pagerState = rememberPagerState { items.size }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 12.dp,
            key = { items.getOrNull(it)?.mangaId ?: it },
        ) { page ->
            val item = items.getOrNull(page) ?: return@HorizontalPager
            HeroCard(
                item = item,
                onClickRead = { onClickRead(item) },
                onClickCover = { onClickCover(item) },
            )
        }
        if (items.size > 1) {
            Row(
                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                repeat(items.size) { index ->
                    val isCurrent = pagerState.currentPage == index
                    val width by animateDpAsState(if (isCurrent) 18.dp else 6.dp, label = "heroDot")
                    Box(
                        modifier = Modifier
                            .size(width = width, height = 6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = if (isCurrent) 1f else 0.3f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroCard(
    item: ContinueReadingViewModel.Item,
    onClickRead: () -> Unit,
    onClickCover: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .bouncyPress(interactionSource, pressedScale = 0.97f)
            .fillMaxWidth()
            .height(HeroHeight)
            .clip(HeroShape)
            .background(HeroShade)
            .glassEdge(HeroShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClickRead,
            ),
    ) {
        AsyncImage(
            model = item.cover,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.75f)
                .glassBlur(26.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to HeroShade.copy(alpha = 0.25f),
                        1f to HeroShade.copy(alpha = 0.78f),
                    ),
                ),
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
        ) {
            MangaCover.Book(
                data = item.cover,
                modifier = Modifier.fillMaxHeight(),
                shape = RoundedCornerShape(18.dp),
                onClick = onClickCover,
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(MR.strings.label_continue_reading),
                    color = MaterialTheme.colorScheme.primary.readableOnShade(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = item.title,
                    modifier = Modifier.padding(top = 4.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.progressText(),
                    modifier = Modifier.padding(top = 4.dp),
                    color = Color.White.copy(alpha = 0.76f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.weight(1f))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(start = 12.dp, top = 8.dp, end = 18.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = MaterialSymbols.RoundedFilled.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(MR.strings.action_resume),
                        modifier = Modifier.padding(start = 6.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueReadingViewModel.Item.progressText(): String {
    if (isChapterRead) return stringResource(MR.strings.continue_next_chapter)
    val pageText = stringResource(MR.strings.bookmark_page_number, page)
    if (chapterNumber < 0) return pageText
    val chapterText = stringResource(MR.strings.display_mode_chapter, formatChapterNumber(chapterNumber))
    return "$chapterText \u2022 $pageText"
}

/** The shade is always dark, but a light theme has a dark accent. */
private fun Color.readableOnShade(): Color = if (luminance() < 0.3f) Color.White.copy(alpha = 0.85f) else this
