package eu.kanade.tachiyomi.ui.journal

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.social.Loaded
import eu.kanade.tachiyomi.ui.social.rememberLoaded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.app.di.appGraph
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.FilterChip
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.ceil
import kotlin.random.Random

/** Rolls a comic that suits what the user reads from day to day, with more of them below. */
class DiceScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val haptic = LocalHapticFeedback.current
        val graph = context.appGraph
        val scope = rememberCoroutineScope()
        var isNew by rememberSaveable { mutableStateOf(true) }
        var answer by rememberSaveable { mutableStateOf(Answer.None) }
        var mangaId by rememberSaveable { mutableStateOf<Long?>(null) }
        var because by rememberSaveable { mutableStateOf<String?>(null) }
        var face by rememberSaveable { mutableIntStateOf(5) }
        var isRolling by remember { mutableStateOf(false) }
        val turn = remember { Animatable(0f) }

        val result by rememberLoaded(mangaId) { mangaId?.let { graph.getManga.await(it) } }
        val suggestions by rememberLoaded { graph.comicDice.recommend() }

        fun roll() {
            if (isRolling) return
            isRolling = true
            answer = Answer.None
            mangaId = null
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch {
                try {
                    val rolled = coroutineScope {
                        val roll = async { if (isNew) graph.comicDice.rollNew() else graph.comicDice.rollLibrary() }
                        var steps = 0
                        while (steps++ < MIN_STEPS || !roll.isCompleted) {
                            turn.animateTo(turn.value + 90f, tween(STEP_MILLIS, easing = LinearEasing))
                            face = Random.nextInt(1, 7)
                        }
                        roll.await()
                    }
                    turn.animateTo(ceil(turn.value / 360f) * 360f, spring(Spring.DampingRatioMediumBouncy))
                    turn.snapTo(0f)
                    when (rolled) {
                        is ComicDice.Result.Found -> {
                            because = rolled.because
                            mangaId = rolled.manga.id
                            answer = Answer.Found
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        ComicDice.Result.NoHabits -> answer = Answer.NoHabits
                        ComicDice.Result.Nothing -> answer = if (isNew) Answer.NothingNew else Answer.NothingUnread
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logcat(LogPriority.WARN, e)
                    answer = Answer.Failed
                } finally {
                    isRolling = false
                }
            }
        }
        val read = { manga: Manga ->
            scope.launch {
                val chapter = withContext(Dispatchers.IO) { graph.getNextChapters.await(manga.id).firstOrNull() }
                if (chapter != null) context.startActivity(ReaderActivity.newIntent(context, manga.id, chapter.id))
            }
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.dice_title),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = contentPadding.calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            true to MR.strings.dice_new,
                            false to MR.strings.dice_library,
                        ).forEach { (value, title) ->
                            FilterChip(
                                selected = isNew == value,
                                enabled = !isRolling,
                                onClick = {
                                    if (isNew != value) {
                                        isNew = value
                                        answer = Answer.None
                                        mangaId = null
                                    }
                                },
                                label = { Text(stringResource(title)) },
                            )
                        }
                    }
                }
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        Die(face = face, turn = { turn.value }, onClick = ::roll)
                        Text(
                            text = stringResource(if (isRolling) MR.strings.dice_rolling else MR.strings.dice_tap),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                val manga = (result as? Loaded.Ready)?.value
                if (answer == Answer.Found && manga != null) {
                    item(key = "result") {
                        Comic(manga, because, navigator::push, Modifier.animateItem()) {
                            if (because == null) {
                                Button(onClick = { read(manga) }) { Text(stringResource(MR.strings.pick_read)) }
                            }
                        }
                    }
                }
                answer.message?.let { item { Info(stringResource(it)) } }

                when (val state = suggestions) {
                    Loaded.Loading -> item {
                        Heading(stringResource(MR.strings.dice_recommended))
                        CircularProgressIndicator(modifier = Modifier.padding(24.dp))
                    }
                    Loaded.Failed -> Unit
                    is Loaded.Ready -> state.value?.takeIf { it.comics.isNotEmpty() }?.let { suggested ->
                        item {
                            Heading(stringResource(MR.strings.dice_recommended))
                            suggested.source?.let {
                                Text(
                                    text = stringResource(MR.strings.dice_source, it),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        items(suggested.comics, key = { it.manga.id }) {
                            Comic(it.manga, it.because, navigator::push)
                        }
                    }
                }
            }
        }
    }

    private enum class Answer(val message: dev.icerock.moko.resources.StringResource? = null) {
        None,
        Found,
        NoHabits(MR.strings.dice_no_habits),
        NothingNew(MR.strings.dice_nothing_new),
        NothingUnread(MR.strings.pick_nothing_unread),
        Failed(MR.strings.internal_error),
    }

    private companion object {
        const val STEP_MILLIS = 130
        const val MIN_STEPS = 7
    }
}

@Composable
private fun Comic(
    manga: Manga,
    because: String?,
    onOpen: (MangaScreen) -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    val dice = LocalContext.current.appGraph.comicDice
    val source by produceState<String?>(null, manga.source) { value = dice.sourceName(manga.source) }
    ComicRow(
        cover = manga.asMangaCover(),
        title = manga.title,
        details = listOfNotNull(
            because?.let { stringResource(MR.strings.dice_because, it) },
            source,
            manga.genre.orEmpty().filter { ':' !in it }.take(3).joinToString().takeIf { it.isNotBlank() },
        ),
        onClick = { onOpen(MangaScreen(manga.id, because != null)) },
        modifier = modifier,
    ) { actions() }
}

@Composable
private fun Die(face: Int, turn: () -> Float, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Canvas(
        modifier = Modifier
            .size(140.dp)
            .graphicsLayer { rotationZ = turn() }
            .clip(RoundedCornerShape(32.dp))
            .clickable(onClickLabel = stringResource(MR.strings.dice_roll), role = Role.Button, onClick = onClick),
    ) {
        drawRoundRect(
            brush = Brush.linearGradient(listOf(colors.primary, colors.tertiary)),
            cornerRadius = CornerRadius(32.dp.toPx()),
        )
        PIPS.getValue(face).forEach { (x, y) ->
            drawCircle(
                color = colors.onPrimary,
                radius = size.width * 0.085f,
                center = Offset(size.width * x, size.height * y),
            )
        }
    }
}

private const val NEAR = 0.26f
private const val FAR = 0.74f
private val PIPS = run {
    val middle = listOf(0.5f to 0.5f)
    val two = listOf(NEAR to NEAR, FAR to FAR)
    val four = two + listOf(NEAR to FAR, FAR to NEAR)
    mapOf(
        1 to middle,
        2 to two,
        3 to two + middle,
        4 to four,
        5 to four + middle,
        6 to four + listOf(NEAR to 0.5f, FAR to 0.5f),
    )
}
