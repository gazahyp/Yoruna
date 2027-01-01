package eu.kanade.tachiyomi.ui.journal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.bookmark.BookmarksScreen
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.CalendarMonth
import mihon.icons.materialsymbols.rounded.Casino
import mihon.icons.materialsymbols.rounded.Download
import mihon.icons.materialsymbols.rounded.Explore
import mihon.icons.materialsymbols.rounded.Favorite
import mihon.icons.materialsymbols.rounded.LocalLibrary
import mihon.icons.materialsymbols.rounded.QueryStats
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.glass.glassCard
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

/** Everything around the user's own reading in one place. */
class JournalScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val entries = listOf(
            Entry(MR.strings.dice_title, MR.strings.dice_summary, MaterialSymbols.Rounded.Casino) { DiceScreen() },
            Entry(MR.strings.pick_title, MR.strings.pick_summary, MaterialSymbols.Rounded.Explore) { PickScreen() },
            Entry(MR.strings.calendar_title, MR.strings.calendar_summary, MaterialSymbols.Rounded.CalendarMonth) {
                CalendarScreen()
            },
            Entry(MR.strings.recap_title, MR.strings.recap_summary, MaterialSymbols.Rounded.QueryStats) {
                RecapScreen()
            },
            Entry(MR.strings.own_status_title, MR.strings.own_status_summary, MaterialSymbols.Rounded.LocalLibrary) {
                StatusScreen()
            },
            Entry(MR.strings.gallery_title, MR.strings.gallery_summary, MaterialSymbols.Rounded.Favorite) {
                BookmarksScreen(BookmarksScreen.GALLERY)
            },
            Entry(MR.strings.trip_title, MR.strings.trip_summary, MaterialSymbols.Rounded.Download) { TripScreen() },
        )
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.journal_title),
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
                items(entries) { entry -> EntryCard(entry, onClick = { navigator.push(entry.screen()) }) }
            }
        }
    }
}

private class Entry(
    val title: StringResource,
    val summary: StringResource,
    val icon: ImageVector,
    val screen: () -> Screen,
)

@Composable
private fun EntryCard(entry: Entry, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassCard(CardShape)
            .clip(CardShape)
            .clickable(onClick = onClick)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = entry.icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp),
        )
        Column {
            Text(
                text = stringResource(entry.title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(entry.summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
