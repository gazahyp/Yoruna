package eu.kanade.tachiyomi.ui.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.ui.ReadingGoal
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.KeyboardArrowLeft
import mihon.icons.materialsymbols.rounded.KeyboardArrowRight
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.glass.glassCard
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** What the user read on each day. */
class CalendarScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val graph = LocalContext.current.appGraph
        val journal = graph.readingJournal
        val today = remember { LocalDate.now() }
        var month by rememberSaveable { mutableStateOf(YearMonth.from(today)) }
        var day by rememberSaveable { mutableStateOf(today) }
        LaunchedEffect(Unit) { journal.importHistory() }

        val entries by remember(month) { journal.changes(month) }.collectAsState(emptyMap())
        val hidden by remember { graph.categoryLock.hidden }.collectAsState(null)
        val timesText by remember { graph.uiPreferences.readingDays.changes() }.collectAsState("")
        val times = remember(timesText) { ReadingGoal.parse(timesText) }
        val millisOf = { date: LocalDate ->
            maxOf(times[date] ?: 0, entries[date.dayOfMonth].orEmpty().sumOf { it.millis })
        }
        val days = (1..month.lengthOfMonth()).map(month::atDay)

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.calendar_title),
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
                    Column(modifier = Modifier.glassCard(CardShape).padding(12.dp)) {
                        MonthBar(
                            month = month,
                            canGoOn = month < YearMonth.from(today),
                            onChange = {
                                month = it
                                day = if (it == YearMonth.from(today)) today else it.atEndOfMonth()
                            },
                        )
                        MonthGrid(
                            days = days,
                            selected = day,
                            today = today,
                            isRead = { it.dayOfMonth in entries || millisOf(it) > 0 },
                            millisOf = millisOf,
                            onClick = { day = it },
                        )
                        val readDays = days.count { it.dayOfMonth in entries || millisOf(it) > 0 }
                        val chapters = entries.values.sumOf { list -> list.sumOf { it.chapters } }
                        val millis = days.sumOf(millisOf)
                        Text(
                            text = listOfNotNull(
                                pluralStringResource(MR.plurals.day, readDays, readDays),
                                chaptersText(chapters),
                                if (millis > 0) durationText(millis) else null,
                            ).joinToString(" \u2022 "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        )
                    }
                }
                item {
                    Heading(day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)))
                }
                val read = entries[day.dayOfMonth].orEmpty()
                    .filter { hidden?.contains(it.source, it.url) == false }
                    .sortedByDescending { it.millis }
                if (read.isEmpty()) {
                    item { Info(stringResource(MR.strings.calendar_empty_day)) }
                }
                items(read, key = { it.key }) { entry ->
                    val manga by produceState<Manga?>(null, entry.key) {
                        value = graph.getMangaByUrlAndSourceId.await(entry.url, entry.source)
                    }
                    ComicRow(
                        cover = manga?.asMangaCover(),
                        title = entry.title,
                        details = listOfNotNull(
                            entry.chapters.takeIf { it > 0 }?.let { chaptersText(it) },
                            entry.millis.takeIf { it > 0 }?.let { durationText(it) },
                        ),
                        onClick = { manga?.let { navigator.push(MangaScreen(it.id)) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthBar(month: YearMonth, canGoOn: Boolean, onChange: (YearMonth) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(month.minusMonths(1)) }) {
            Icon(MaterialSymbols.Rounded.KeyboardArrowLeft, stringResource(MR.strings.calendar_previous))
        }
        Text(
            text = monthName(month),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { onChange(month.plusMonths(1)) }, enabled = canGoOn) {
            Icon(MaterialSymbols.Rounded.KeyboardArrowRight, stringResource(MR.strings.calendar_next))
        }
    }
}

internal fun monthName(month: YearMonth): String {
    val name = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()))
    return name.replaceFirstChar { it.titlecase(Locale.getDefault()) }
}

@Composable
private fun MonthGrid(
    days: List<LocalDate>,
    selected: LocalDate,
    today: LocalDate,
    isRead: (LocalDate) -> Boolean,
    millisOf: (LocalDate) -> Long,
    onClick: (LocalDate) -> Unit,
) {
    val locale = Locale.getDefault()
    val first = WeekFields.of(locale).firstDayOfWeek
    val names = (0L..6L).map { first.plus(it).getDisplayName(TextStyle.NARROW_STANDALONE, locale) }
    val before = (days.first().dayOfWeek.value - first.value + 7) % 7
    val cells = List<LocalDate?>(before) { null } + days
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            names.forEach {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(7) { index ->
                    val day = week.getOrNull(index)
                    if (day == null) {
                        Box(modifier = Modifier.weight(1f))
                    } else {
                        DayCell(
                            day = day,
                            // An hour has the full color
                            strength = if (isRead(day)) 0.25f + 0.75f * (millisOf(day) / HOUR).coerceAtMost(1f) else 0f,
                            isSelected = day == selected,
                            isEnabled = day <= today,
                            onClick = { onClick(day) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: LocalDate,
    strength: Float,
    isSelected: Boolean,
    isEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(colors.primary.copy(alpha = strength))
            .then(if (isSelected) Modifier.border(2.dp, colors.onSurface, shape) else Modifier)
            .clickable(enabled = isEnabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = day.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            color = when {
                !isEnabled -> colors.onSurface.copy(alpha = 0.38f)
                strength > 0.6f -> colors.onPrimary
                else -> colors.onSurface
            },
        )
    }
}

private const val HOUR = 60 * 60_000f
