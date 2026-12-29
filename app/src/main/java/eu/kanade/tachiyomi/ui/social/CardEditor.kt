package eu.kanade.tachiyomi.ui.social

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Save
import mihon.icons.materialsymbols.rounded.Share
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ActionButton
import tachiyomi.presentation.core.components.material.FilterChip
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import kotlin.math.roundToInt

/** Turns the cover, a score, and a few words of the user into one picture. */
@Composable
fun ComicCardDialog(manga: Manga, onDismissRequest: () -> Unit) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .systemBarsPadding()
                    .imePadding(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismissRequest) {
                        Icon(MaterialSymbols.Rounded.Close, stringResource(MR.strings.action_close))
                    }
                    Text(
                        text = stringResource(MR.strings.social_comic_card),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                ComicCardEditor(manga)
            }
        }
    }
}

@Composable
private fun ComicCardEditor(manga: Manga) {
    val graph = LocalContext.current.appGraph
    val cards = graph.shareCards
    var cover by remember { mutableStateOf<Bitmap?>(null) }
    var isReady by remember { mutableStateOf(false) }
    var score by rememberSaveable { mutableFloatStateOf(-1f) }
    var comment by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(manga.id) {
        cover = cards.cover(manga)
        if (score < 0) {
            score = graph.readingProfile.scoreOf(manga.id)?.let { (it * 2).roundToInt() / 2f }?.coerceIn(0f, 10f) ?: 0f
        }
        isReady = true
    }
    CardEditor(
        name = manga.title,
        draw = if (isReady) {
            { shape -> cards.comic(cover, manga.title, score, comment, shape) }
        } else {
            null
        },
        keys = arrayOf(score, comment),
    ) {
        Text(
            text = if (score > 0) {
                stringResource(MR.strings.social_score, if (score % 1f == 0f) score.toInt().toString() else "$score")
            } else {
                stringResource(MR.strings.social_score_none)
            },
            style = MaterialTheme.typography.titleSmall,
        )
        Slider(
            value = score.coerceAtLeast(0f),
            onValueChange = { score = (it * 2).roundToInt() / 2f },
            valueRange = 0f..10f,
            steps = 19,
        )
        OutlinedTextField(
            value = comment,
            onValueChange = { comment = it.take(ShareCards.MAX_COMMENT) },
            label = { Text(stringResource(MR.strings.social_comment)) },
            supportingText = { Text("${comment.length}/${ShareCards.MAX_COMMENT}") },
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The time that the user read, the record, and the favourites as one picture. */
class ProfileCardScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val graph = LocalContext.current.appGraph
        val cards = graph.shareCards
        val name by graph.uiPreferences.socialName.collectAsState()
        val loaded by rememberLoaded {
            val profile = graph.readingProfile.load()
            profile to profile.entries.filter { it.readCount > 0 }.take(3).map { cards.cover(it.manga) }
        }
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.social_profile_card),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            when (val state = loaded) {
                Loaded.Loading -> LoadingScreen()
                Loaded.Failed -> EmptyScreen(MR.strings.social_failed)
                is Loaded.Ready -> Box(modifier = Modifier.padding(contentPadding).imePadding()) {
                    val (profile, covers) = state.value
                    CardEditor(
                        name = stringResource(MR.strings.social_profile_card),
                        draw = { shape -> cards.profile(name, profile, covers, shape) },
                        keys = arrayOf(name),
                    ) { NameField() }
                }
            }
        }
    }
}

@Composable
internal fun NameField(modifier: Modifier = Modifier) {
    val preference = LocalContext.current.appGraph.uiPreferences.socialName
    var name by rememberSaveable { mutableStateOf(preference.get()) }
    OutlinedTextField(
        value = name,
        onValueChange = {
            name = it.take(24)
            preference.set(name.trim())
        },
        label = { Text(stringResource(MR.strings.social_name)) },
        supportingText = { Text(stringResource(MR.strings.social_name_summary)) },
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * @param draw null while the parts still load.
 * @param keys what the picture depends on, next to its shape.
 */
@Composable
internal fun CardEditor(
    name: String,
    draw: (suspend (ShareCards.Shape) -> Bitmap)?,
    keys: Array<Any?>,
    options: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val cards = context.appGraph.shareCards
    val scope = rememberCoroutineScope()
    var shape by rememberSaveable { mutableStateOf(ShareCards.Shape.Chat) }
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(shape, draw != null, *keys) {
        if (draw == null) return@LaunchedEffect
        // Not for every letter
        if (picture != null) delay(200)
        picture = draw(shape)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = if (shape == ShareCards.Shape.Story) 220.dp else 280.dp)
                .fillMaxWidth()
                .aspectRatio(ShareCards.WIDTH.toFloat() / shape.height)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            picture?.let {
                Image(bitmap = it.asImageBitmap(), contentDescription = name, modifier = Modifier.fillMaxSize())
            } ?: CircularProgressIndicator()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = shape == ShareCards.Shape.Chat,
                onClick = { shape = ShareCards.Shape.Chat },
                label = { Text(stringResource(MR.strings.social_shape_chat)) },
            )
            FilterChip(
                selected = shape == ShareCards.Shape.Story,
                onClick = { shape = ShareCards.Shape.Story },
                label = { Text(stringResource(MR.strings.social_shape_story)) },
            )
        }
        Column(modifier = Modifier.widthIn(max = 480.dp)) { options() }

        // Draws it again, because the preview can still be behind the last letter
        val run = { action: suspend (Bitmap) -> Unit ->
            if (draw != null) {
                scope.launch {
                    try {
                        action(draw(shape))
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logcat(LogPriority.ERROR, e)
                        context.toast(MR.strings.error_saving_picture)
                    }
                }
            }
        }
        Row(modifier = Modifier.widthIn(max = 480.dp)) {
            ActionButton(
                title = stringResource(MR.strings.action_save),
                icon = MaterialSymbols.Rounded.Save,
                onClick = {
                    run {
                        cards.save(it, name)
                        context.toast(MR.strings.picture_saved)
                    }
                },
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                title = stringResource(MR.strings.action_share),
                icon = MaterialSymbols.Rounded.Share,
                onClick = { run { context.startActivity(cards.share(it, name)) } },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
