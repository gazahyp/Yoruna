package eu.kanade.tachiyomi.ui.social

import android.content.Context
import android.content.Intent
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.reader.translate.Wording
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Share
import mihon.icons.materialsymbols.rounded.Star
import mihon.icons.materialsymbols.roundedfilled.Star
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ListGroupHeader
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.AlertDialog
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

/** The rating of the user for a comic, and what other readers think of it. */
class ReviewsScreen(private val title: String) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val graph = context.appGraph
        var attempt by remember { mutableIntStateOf(0) }
        val loaded by rememberLoaded(attempt) { graph.readerReviews.load(title) }
        val found = (loaded as? Loaded.Ready)?.value

        val mine by graph.myReviews.all.collectAsState()
        val review = mine[MyReviews.key(title)]
        // The number of stars that the dialog starts with, 0 when it is closed
        var editing by rememberSaveable { mutableIntStateOf(0) }
        if (editing > 0) {
            ReviewDialog(
                initialRating = editing,
                initialText = review?.text.orEmpty(),
                canDelete = review != null,
                onSave = { rating, text ->
                    graph.myReviews.save(MyReview(title, rating, text.trim(), System.currentTimeMillis()))
                    editing = 0
                },
                onDelete = {
                    graph.myReviews.remove(title)
                    editing = 0
                },
                onDismiss = { editing = 0 },
            )
        }

        var comments by remember(found) { mutableStateOf(found?.comments?.items.orEmpty()) }
        var page by remember(found) { mutableIntStateOf(1) }
        var isLoadingMore by remember(found) { mutableStateOf(false) }
        var isTranslated by rememberSaveable { mutableStateOf(false) }
        val translations = remember { mutableStateMapOf<String, String>() }
        LaunchedEffect(isTranslated, comments, found) {
            if (!isTranslated) return@LaunchedEffect
            val texts = comments.flatMap { listOf(it.title, it.text) } +
                found?.opinions?.media?.reviews?.nodes.orEmpty().map { it.summary.orEmpty() }
            val missing = texts.filter { it.isNotBlank() && it !in translations }.distinct()
            if (missing.isEmpty()) return@LaunchedEffect
            val target = appLanguage()
            try {
                graph.onlineTranslator.translate(missing, "auto", target).forEachIndexed { i, answer ->
                    translations[missing[i]] = Wording.polish(missing[i], answer, target)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                isTranslated = false
                context.toast(MR.strings.translate_failed)
            }
        }
        val show = { text: String -> if (isTranslated) translations[text] ?: text else text }
        val open = { url: String? ->
            if (url != null && (isAnilist(url) || isMangaUpdates(url))) context.openInBrowser(url)
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.social_reviews),
                    subtitle = title,
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            val media = found?.opinions?.media
            val anilistReviews = media?.reviews?.nodes.orEmpty().filter { !it.summary.isNullOrBlank() }
            ScrollbarLazyColumn(contentPadding = contentPadding) {
                item(key = "mine") {
                    MyReviewCard(
                        review = review,
                        onEdit = { editing = it },
                        onShare = { review?.let { context.share(it) } },
                    )
                }
                if (loaded == Loaded.Loading) {
                    item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                if (loaded == Loaded.Failed || found?.isPartly == true) {
                    item(key = "failed") {
                        val text = if (found == null) MR.strings.social_no_answer else MR.strings.review_partly
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        ) {
                            SmallText(stringResource(text))
                            TextButton(onClick = { attempt++ }) { Text(stringResource(MR.strings.action_retry)) }
                        }
                    }
                }
                if (found == null) return@ScrollbarLazyColumn

                val score = found.series?.rating?.takeIf { it > 0 }
                if (score != null || media?.averageScore != null) {
                    item(key = "score") { ScoreCard(score, found.series?.votes, media?.averageScore) }
                }
                if (found.opinions?.friends.orEmpty().isNotEmpty()) {
                    item { ListGroupHeader(text = stringResource(MR.strings.social_friends)) }
                    items(found.opinions?.friends.orEmpty()) { FriendItem(it, onClick = { open(it.user?.siteUrl) }) }
                }
                if (comments.isEmpty() && anilistReviews.isEmpty()) {
                    if (!found.isPartly) item { SmallText(stringResource(MR.strings.social_reviews_none)) }
                } else {
                    item(key = "translate") {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Alignment.CenterEnd) {
                            TextButton(onClick = { isTranslated = !isTranslated }) {
                                Text(
                                    stringResource(
                                        if (isTranslated) MR.strings.review_original else MR.strings.review_translate,
                                    ),
                                )
                            }
                        }
                    }
                }
                if (comments.isNotEmpty()) {
                    item { ListGroupHeader(text = stringResource(MR.strings.review_readers, found.comments.total)) }
                }
                items(comments, key = { it.id }) { CommentItem(it, show) }
                val series = found.series
                if (series != null && page * ReaderReviews.PAGE < found.comments.total) {
                    item(key = "more") {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            TextButton(
                                enabled = !isLoadingMore,
                                onClick = {
                                    isLoadingMore = true
                                    scope.launch {
                                        try {
                                            val more = graph.readerReviews.comments(series.id, page + 1)
                                            comments = (comments + more.items).distinctBy { it.id }
                                            page++
                                        } catch (e: Exception) {
                                            if (e is CancellationException && !isTimeout(e)) throw e
                                            context.toast(MR.strings.social_no_answer)
                                        } finally {
                                            isLoadingMore = false
                                        }
                                    }
                                },
                            ) {
                                Text(stringResource(if (isLoadingMore) MR.strings.loading else MR.strings.review_more))
                            }
                        }
                    }
                }
                if (anilistReviews.isNotEmpty()) {
                    item { ListGroupHeader(text = stringResource(MR.strings.review_anilist)) }
                }
                items(anilistReviews) { item ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = {
                            Text(show(item.summary.orEmpty()), style = MaterialTheme.typography.bodyLarge)
                        },
                        supportingContent = {
                            Text(
                                listOfNotNull(
                                    item.user?.name,
                                    item.score?.takeIf { it > 0 }?.let { "$it/100" },
                                ).joinToString(" \u2022 "),
                            )
                        },
                        modifier = Modifier.clickable { open(item.siteUrl) },
                    )
                }
                val threads = found.opinions?.threads.orEmpty()
                if (threads.isNotEmpty()) item { ListGroupHeader(text = stringResource(MR.strings.social_threads)) }
                items(threads) { thread ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(thread.title.orEmpty().trim().replace(Regex("\\s+"), " ")) },
                        supportingContent = { Text(stringResource(MR.strings.social_replies, thread.replyCount ?: 0)) },
                        modifier = Modifier.clickable { open(thread.siteUrl) },
                    )
                }
                item(key = "info") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    ) {
                        SmallText(stringResource(MR.strings.social_reviews_info))
                        if (isMangaUpdates(series?.url)) {
                            TextButton(onClick = { open(series?.url) }) {
                                Text(stringResource(MR.strings.review_open_source))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewCard(content: @Composable () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(16.dp),
    ) {
        content()
    }
}

@Composable
private fun MyReviewCard(review: MyReview?, onEdit: (Int) -> Unit, onShare: () -> Unit) {
    ReviewCard {
        Text(stringResource(MR.strings.review_mine), style = MaterialTheme.typography.titleMedium)
        Stars(rating = review?.rating ?: 0, size = 32.dp, onRate = onEdit)
        if (!review?.text.isNullOrBlank()) {
            Text(review.text, style = MaterialTheme.typography.bodyLarge)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(
                    if (review == null) MR.strings.review_mine_hint else MR.strings.review_mine_private,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (review != null) {
                TextButton(onClick = { onEdit(review.rating) }) { Text(stringResource(MR.strings.action_edit)) }
                IconButton(onClick = onShare) {
                    Icon(MaterialSymbols.Rounded.Share, contentDescription = stringResource(MR.strings.action_share))
                }
            }
        }
    }
}

/** @param score of MangaUpdates, up to 10. @param anilist average there, up to 100. */
@Composable
private fun ScoreCard(score: Double?, votes: Int?, anilist: Int?) {
    val shown = score ?: ((anilist ?: 0) / 10.0)
    ReviewCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = String.format(Locale.getDefault(), "%.1f", shown),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Column(Modifier.weight(1f)) {
                Stars(rating = Math.round(shown / 2).toInt(), size = 18.dp)
                val facts = listOfNotNull(
                    votes?.takeIf { score != null }
                        ?.let { stringResource(MR.strings.review_score_votes, NumberFormat.getInstance().format(it)) },
                    anilist?.let { "AniList: $it%" },
                )
                facts.forEach {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentItem(comment: ReaderReviews.Comment, show: (String) -> String) {
    var isOpen by rememberSaveable(comment.id) { mutableStateOf(false) }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { isOpen = !isOpen }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .animateContentSize(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Text(
                    text = comment.name.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                comment.time?.let {
                    Text(
                        text = " \u2022 " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            comment.score?.let {
                Icon(
                    MaterialSymbols.RoundedFilled.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = " " + NumberFormat.getInstance().format(it) + "/10",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        if (comment.title.isNotBlank()) {
            Text(
                show(comment.title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = show(comment.text),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (isOpen) Int.MAX_VALUE else 6,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** @param onRate null when the stars are only there to look at. */
@Composable
private fun Stars(rating: Int, size: Dp, modifier: Modifier = Modifier, onRate: ((Int) -> Unit)? = null) {
    Row(modifier = modifier) {
        for (star in 1..MyReview.MAX_RATING) {
            val icon = if (star <= rating) MaterialSymbols.RoundedFilled.Star else MaterialSymbols.Rounded.Star
            val tint = if (star <= rating) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            if (onRate == null) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size))
            } else {
                IconButton(onClick = { onRate(star) }) {
                    Icon(
                        icon,
                        contentDescription = stringResource(MR.strings.review_stars, star),
                        tint = tint,
                        modifier = Modifier.size(size),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewDialog(
    initialRating: Int,
    initialText: String,
    canDelete: Boolean,
    onSave: (Int, String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var rating by rememberSaveable { mutableIntStateOf(initialRating) }
    var text by rememberSaveable { mutableStateOf(initialText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(MR.strings.review_mine)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Stars(rating = rating, size = 32.dp, onRate = { rating = it })
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(MyReview.MAX_LETTERS) },
                    label = { Text(stringResource(MR.strings.review_write)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 240.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(rating, text) }) { Text(stringResource(MR.strings.action_save)) }
        },
        dismissButton = {
            Row {
                if (canDelete) {
                    TextButton(onClick = onDelete) { Text(stringResource(MR.strings.action_delete)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(MR.strings.action_cancel)) }
            }
        },
    )
}

private fun Context.share(review: MyReview) {
    val text = listOf(review.title + "\n" + review.stars, review.text, stringResource(MR.strings.review_shared_from))
        .filter { it.isNotBlank() }
        .joinToString("\n\n")
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(intent, stringResource(MR.strings.action_share)))
}

private fun appLanguage(): String =
    (AppCompatDelegate.getApplicationLocales()[0] ?: Locale.getDefault()).language.let { if (it == "in") "id" else it }

private fun isTimeout(e: Exception) = e is kotlinx.coroutines.TimeoutCancellationException

/** The address comes from outside, so it only opens when it stays there. */
private fun isMangaUpdates(url: String?): Boolean = url != null && url.startsWith("https://www.mangaupdates.com/")
