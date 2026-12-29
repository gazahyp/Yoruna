package eu.kanade.tachiyomi.ui.social

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import eu.kanade.tachiyomi.util.system.openInBrowser
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Person
import mihon.icons.materialsymbols.rounded.Refresh
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ListGroupHeader
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.EmptyScreenAction
import tachiyomi.presentation.core.screens.LoadingScreen

/** What readers on AniList think of a comic. */
class ReviewsScreen(private val title: String) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        var attempt by remember { mutableIntStateOf(0) }
        val loaded by rememberLoaded(attempt) { context.appGraph.anilistSocial.opinions(title) }
        val open = { url: String? -> if (isAnilist(url)) context.openInBrowser(url!!) }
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
            val opinions = when (val state = loaded) {
                Loaded.Loading -> return@Scaffold LoadingScreen()
                Loaded.Failed -> return@Scaffold NoAnswer { attempt++ }
                is Loaded.Ready -> state.value
            }
            val media = opinions.media ?: return@Scaffold EmptyScreen(MR.strings.social_reviews_unknown)
            val reviews = media.reviews?.nodes.orEmpty()
            ScrollbarLazyColumn(contentPadding = contentPadding) {
                item {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(media.name) },
                        supportingContent = {
                            Text(
                                media.averageScore?.let { stringResource(MR.strings.social_average, it) }
                                    ?: stringResource(MR.strings.social_score_none),
                            )
                        },
                        modifier = Modifier.clickable { open(media.siteUrl) },
                    )
                }
                if (opinions.friends.isNotEmpty()) {
                    item { ListGroupHeader(text = stringResource(MR.strings.social_friends)) }
                    items(opinions.friends) { FriendItem(it, onClick = { open(it.user?.siteUrl) }) }
                }
                item { ListGroupHeader(text = stringResource(MR.strings.social_reviews)) }
                if (reviews.isEmpty()) item { SmallText(stringResource(MR.strings.social_reviews_none)) }
                items(reviews) { review ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = {
                            Text(review.summary.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                        },
                        supportingContent = {
                            Text(
                                listOfNotNull(
                                    review.user?.name,
                                    review.score?.takeIf { it > 0 }?.let { "$it/100" },
                                ).joinToString(" \u2022 "),
                            )
                        },
                        modifier = Modifier.clickable { open(review.siteUrl) },
                    )
                }
                if (opinions.threads.isNotEmpty()) {
                    item { ListGroupHeader(text = stringResource(MR.strings.social_threads)) }
                }
                items(opinions.threads) { thread ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(thread.title.orEmpty().trim().replace(Regex("\\s+"), " ")) },
                        supportingContent = { Text(stringResource(MR.strings.social_replies, thread.replyCount ?: 0)) },
                        modifier = Modifier.clickable { open(thread.siteUrl) },
                    )
                }
                item { SmallText(stringResource(MR.strings.social_reviews_info)) }
            }
        }
    }
}

/** What the friends of the user on AniList read last. */
class FriendsScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val social = LocalContext.current.appGraph.anilistSocial
        var attempt by remember { mutableIntStateOf(0) }
        val isLoggedIn = social.isLoggedIn
        val loaded by rememberLoaded(attempt, isLoggedIn) { if (isLoggedIn) social.friendActivity() else emptyList() }
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.social_friends),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            if (!isLoggedIn) {
                EmptyScreen(
                    MR.strings.social_friends_login,
                    actions = listOf(
                        EmptyScreenAction(MR.strings.login, MaterialSymbols.Rounded.Person) {
                            navigator.push(SettingsScreen(SettingsScreen.Destination.Tracking))
                        },
                    ),
                )
                return@Scaffold
            }
            val friends = when (val state = loaded) {
                Loaded.Loading -> return@Scaffold LoadingScreen()
                Loaded.Failed -> return@Scaffold NoAnswer { attempt++ }
                is Loaded.Ready -> state.value
            }
            if (friends.isEmpty()) return@Scaffold EmptyScreen(MR.strings.social_friends_empty)
            ScrollbarLazyColumn(contentPadding = contentPadding) {
                items(friends) { activity ->
                    val title = activity.media?.name.orEmpty()
                    FriendItem(activity, title) { navigator.push(GlobalSearchScreen(title)) }
                }
            }
        }
    }
}

@Composable
private fun NoAnswer(onRetry: () -> Unit) {
    EmptyScreen(
        MR.strings.social_no_answer,
        actions = listOf(EmptyScreenAction(MR.strings.action_retry, MaterialSymbols.Rounded.Refresh, onRetry)),
    )
}

/** @param title of the comic, when the screen is not about one comic. */
@Composable
private fun FriendItem(activity: AnilistSocial.Activity, title: String? = null, onClick: () -> Unit) {
    val name = activity.user?.name.orEmpty()
    val facts = listOfNotNull(
        name.takeIf { title != null },
        statusOf(activity)?.let { stringResource(it) },
        activity.progress?.takeIf { it > 0 }?.let { stringResource(MR.strings.social_progress, it) },
        activity.score?.takeIf { it > 0 }?.let { "${it.toInt()}/100" },
    )
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = { Text(title ?: name) },
        supportingContent = { Text(facts.joinToString(" \u2022 ")) },
        leadingContent = {
            if (title != null) {
                MangaCover.Book(data = activity.media?.coverImage?.large, modifier = Modifier.height(72.dp))
            } else {
                AsyncImage(
                    model = activity.user?.avatar?.medium,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.padding(vertical = 4.dp).size(40.dp).clip(CircleShape),
                )
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

private fun statusOf(activity: AnilistSocial.Activity): StringResource? = when (activity.status) {
    "CURRENT" -> MR.strings.reading
    "REPEATING" -> MR.strings.repeating
    "COMPLETED" -> MR.strings.completed
    "PAUSED" -> MR.strings.on_hold
    "PLANNING" -> MR.strings.plan_to_read
    "DROPPED" -> MR.strings.dropped
    else -> null
}

/** The address comes from outside, so it only opens when it stays there. */
private fun isAnilist(url: String?): Boolean = url != null && url.startsWith("https://anilist.co/")
