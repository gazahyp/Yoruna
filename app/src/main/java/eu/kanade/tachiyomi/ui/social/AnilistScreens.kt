package eu.kanade.tachiyomi.ui.social

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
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
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Person
import mihon.icons.materialsymbols.rounded.Refresh
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.EmptyScreenAction
import tachiyomi.presentation.core.screens.LoadingScreen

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
internal fun NoAnswer(onRetry: () -> Unit) {
    EmptyScreen(
        MR.strings.social_no_answer,
        actions = listOf(EmptyScreenAction(MR.strings.action_retry, MaterialSymbols.Rounded.Refresh, onRetry)),
    )
}

/** @param title of the comic, when the screen is not about one comic. */
@Composable
internal fun FriendItem(activity: AnilistSocial.Activity, title: String? = null, onClick: () -> Unit) {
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
internal fun isAnilist(url: String?): Boolean = url != null && url.startsWith("https://anilist.co/")
