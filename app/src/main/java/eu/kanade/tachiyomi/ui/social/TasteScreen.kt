package eu.kanade.tachiyomi.ui.social

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.manga.Recommendations
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Check
import mihon.icons.materialsymbols.rounded.Image
import mihon.icons.materialsymbols.rounded.Search
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ActionButton
import tachiyomi.presentation.core.components.ListGroupHeader
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState

/** Shows the taste of the user as a QR code, and reads the one of a friend. */
class TasteScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val graph = LocalContext.current.appGraph
        val receiver = rememberReceiver()
        val owner by graph.uiPreferences.socialName.collectAsState()
        val loaded by rememberLoaded { graph.readingProfile.load() }
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.social_taste),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            val profile = when (val state = loaded) {
                Loaded.Loading -> return@Scaffold LoadingScreen()
                Loaded.Failed -> return@Scaffold EmptyScreen(MR.strings.social_failed)
                is Loaded.Ready -> state.value
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(contentPadding)
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SmallText(stringResource(MR.strings.social_taste_info))
                val code = remember(profile, owner) {
                    if (profile.entries.isEmpty()) {
                        null
                    } else {
                        SharedComics.taste(owner, profile.entries.map { it.manga.title }, profile.genres).toQrText()
                    }
                }
                if (code != null) {
                    QrCode(code, owner.ifEmpty { "Yoruna" })
                } else {
                    SmallText(stringResource(MR.strings.social_list_empty))
                }
                Row(modifier = Modifier.widthIn(max = 480.dp).padding(horizontal = 16.dp)) {
                    ActionButton(
                        title = stringResource(MR.strings.social_scan),
                        icon = MaterialSymbols.Rounded.Search,
                        onClick = receiver.scan,
                        modifier = Modifier.weight(1f),
                    )
                    ActionButton(
                        title = stringResource(MR.strings.social_pick_qr),
                        icon = MaterialSymbols.Rounded.Image,
                        onClick = receiver.pickPicture,
                        modifier = Modifier.weight(1f),
                    )
                }
                NameField(modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 480.dp))
            }
        }
    }
}

/** @param text the taste of a friend, as it was in the QR code. */
class TasteResultScreen(private val text: String) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val graph = LocalContext.current.appGraph
        val taste = remember { SharedComics.parse(text) }
        val loaded by rememberLoaded {
            val profile = graph.readingProfile.load()
            val match = taste!!.match(profile.entries.map { it.manga.title }, profile.genres)
            // The user already has these, also when nobody may know
            val secrets = profile.secrets.map { it.manga.title }
            match.copy(
                recommended = match.recommended.filter { title -> secrets.none { Recommendations.isSame(it, title) } },
            )
        }
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.social_taste),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            val match = when (val state = loaded) {
                Loaded.Loading -> return@Scaffold LoadingScreen()
                Loaded.Failed -> return@Scaffold EmptyScreen(MR.strings.social_failed)
                is Loaded.Ready -> state.value
            }
            val friend = taste?.owner.orEmpty().ifEmpty { stringResource(MR.strings.social_a_friend) }
            ScrollbarLazyColumn(contentPadding = contentPadding) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${match.percent}%",
                            style = MaterialTheme.typography.displayLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(MR.strings.social_taste_result, friend),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        LinearProgressIndicator(
                            progress = { match.percent / 100f },
                            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
                        )
                    }
                }
                item { ListGroupHeader(text = stringResource(MR.strings.social_taste_shared, match.shared.size)) }
                if (match.shared.isEmpty()) {
                    item { SmallText(stringResource(MR.strings.social_taste_none)) }
                }
                items(match.shared.size) { index ->
                    TextPreferenceWidget(title = match.shared[index], icon = MaterialSymbols.Rounded.Check)
                }
                if (match.recommended.isNotEmpty()) {
                    item { ListGroupHeader(text = stringResource(MR.strings.social_taste_recommended, friend)) }
                }
                items(match.recommended.size) { index ->
                    val title = match.recommended[index]
                    TextPreferenceWidget(
                        title = title,
                        icon = MaterialSymbols.Rounded.Search,
                        onPreferenceClick = { navigator.push(GlobalSearchScreen(title)) },
                    )
                }
            }
        }
    }
}
