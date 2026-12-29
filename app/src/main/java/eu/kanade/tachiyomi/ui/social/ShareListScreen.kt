package eu.kanade.tachiyomi.ui.social

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Folder
import mihon.icons.materialsymbols.rounded.Share
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ActionButton
import tachiyomi.presentation.core.components.material.FilterChip
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.source.local.isLocal

/** Hands the comics of one category to a friend. */
class ShareListScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val graph = context.appGraph
        val scope = rememberCoroutineScope()
        val owner by graph.uiPreferences.socialName.collectAsState()
        val loaded by rememberLoaded {
            val profile = graph.readingProfile.load()
            val categories = graph.getCategories.await().filter { category ->
                profile.entries.any { category.id in it.categories && !it.manga.isLocal() }
            }
            profile to categories
        }
        var chosenId by rememberSaveable { mutableLongStateOf(-1) }
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.social_list),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            val ready = when (val state = loaded) {
                Loaded.Loading -> return@Scaffold LoadingScreen()
                Loaded.Failed -> return@Scaffold EmptyScreen(MR.strings.social_failed)
                is Loaded.Ready -> state.value
            }
            val (profile, categories) = ready
            val chosen = categories.find { it.id == chosenId } ?: categories.firstOrNull()
                ?: return@Scaffold EmptyScreen(MR.strings.social_list_empty)
            val defaultName = stringResource(MR.strings.label_default)
            val listName = if (chosen.isSystemCategory) defaultName else chosen.name
            // The last list stays until the next one is ready, so the name field keeps its focus while the user types
            val current by produceState<SharedComics?>(null, chosen.id, owner, ready) {
                val comics = profile.entries.filter { chosen.id in it.categories }.map { it.manga }
                value = graph.sharedLibrary.listOf(if (chosen.isSystemCategory) "" else chosen.name, owner, comics)
            }
            val list = current ?: return@Scaffold LoadingScreen()
            val secretCount = profile.secrets.count { chosen.id in it.categories }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(contentPadding)
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    categories.forEach { category ->
                        FilterChip(
                            selected = category.id == chosen.id,
                            onClick = { chosenId = category.id },
                            label = { Text(if (category.isSystemCategory) defaultName else category.name) },
                        )
                    }
                }
                Text(
                    text = listName + " \u2022 " + stringResource(MR.strings.social_list_count, list.comics.size),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (secretCount > 0) {
                    SmallText(stringResource(MR.strings.social_list_secret, secretCount))
                }
                val code = remember(list) { list.toQrText() }
                if (code != null) {
                    QrCode(code, listName)
                    SmallText(stringResource(MR.strings.social_list_qr_info))
                } else {
                    SmallText(stringResource(MR.strings.social_list_too_long))
                }
                ActionButton(
                    title = stringResource(MR.strings.social_send_file),
                    icon = MaterialSymbols.Rounded.Folder,
                    onClick = {
                        scope.launch {
                            try {
                                context.startActivity(graph.sharedLibrary.shareFile(list))
                            } catch (_: ActivityNotFoundException) {
                                context.toast(MR.strings.social_failed)
                            }
                        }
                    },
                )
                SmallText(stringResource(MR.strings.social_send_file_info))
                NameField(modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 480.dp))
            }
        }
    }
}

@Composable
internal fun SmallText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
    )
}

/** The code for the camera of a friend, and a button that sends it as a picture to one who is far away. */
@Composable
internal fun QrCode(text: String, name: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val code by produceState<Bitmap?>(null, text) { value = QrCodes.draw(text) }
    Box(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .widthIn(max = 340.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        code?.let {
            Image(bitmap = it.asImageBitmap(), contentDescription = name, modifier = Modifier.fillMaxSize())
        } ?: CircularProgressIndicator()
    }
    ActionButton(
        title = stringResource(MR.strings.social_send_qr),
        icon = MaterialSymbols.Rounded.Share,
        onClick = {
            val picture = code ?: return@ActionButton
            scope.launch { context.startActivity(context.appGraph.shareCards.share(picture, "QR $name")) }
        },
    )
}
