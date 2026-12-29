package eu.kanade.tachiyomi.ui.journal

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.social.CardEditor
import eu.kanade.tachiyomi.ui.social.Loaded
import eu.kanade.tachiyomi.ui.social.NameField
import eu.kanade.tachiyomi.ui.social.rememberLoaded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.FilterChip
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import java.time.YearMonth

/** A month or a year of reading as one picture. */
class RecapScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val graph = LocalContext.current.appGraph
        val cards = graph.shareCards
        val name by remember { graph.uiPreferences.socialName.changes() }
            .collectAsState(graph.uiPreferences.socialName.get())
        val now = remember { YearMonth.now() }
        val periods = remember(now) {
            listOf(
                listOf(now),
                listOf(now.minusMonths(1)),
                (1..now.monthValue).map { now.withMonth(it) },
                (1..12).map { now.minusYears(1).withMonth(it) },
            )
        }
        var selected by rememberSaveable { mutableIntStateOf(0) }
        val period = periods[selected]
        val title = if (selected < 2) monthName(period.first()) else period.first().year.toString()

        val loaded by rememberLoaded(selected) {
            withContext(Dispatchers.IO) {
                graph.readingJournal.importHistory()
                val secrets = graph.uiPreferences.secretManga.get()
                val days = period.flatMap { month ->
                    val entries = graph.readingJournal.month(month).get()
                    (1..month.lengthOfMonth()).map { entries[it].orEmpty() }
                }
                val recap = ReadingRecap.of(days) { it in secrets }
                val covers = recap.comics.take(3).map { entry ->
                    graph.getMangaByUrlAndSourceId.await(entry.url, entry.source)?.let { cards.cover(it) }
                }
                recap to covers
            }
        }
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.recap_title),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            Column(modifier = Modifier.padding(contentPadding)) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    periods.forEachIndexed { index, months ->
                        FilterChip(
                            selected = selected == index,
                            onClick = { selected = index },
                            label = {
                                Text(if (index < 2) monthName(months.first()) else months.first().year.toString())
                            },
                        )
                    }
                }
                when (val state = loaded) {
                    Loaded.Loading -> LoadingScreen()
                    Loaded.Failed -> EmptyScreen(MR.strings.internal_error)
                    is Loaded.Ready -> {
                        val (recap, covers) = state.value
                        if (recap.isEmpty) {
                            EmptyScreen(MR.strings.recap_empty)
                        } else {
                            Box(modifier = Modifier.imePadding()) {
                                CardEditor(
                                    name = "${stringResource(MR.strings.recap_title)} $title",
                                    draw = { shape -> cards.recap(name, title, recap, covers, shape) },
                                    keys = arrayOf(name, recap),
                                ) { NameField() }
                            }
                        }
                    }
                }
            }
        }
    }
}
