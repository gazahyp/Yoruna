package eu.kanade.presentation.more.stats.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.more.stats.data.StatsData
import eu.kanade.presentation.util.toDurationString
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.time.Duration.Companion.milliseconds

/** Each genre with its reading time and a bar that compares it with the first one. */
@Composable
fun FavoriteGenres(genres: List<StatsData.Habits.Genre>) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
        Title(stringResource(MR.strings.label_favorite_genres))
        genres.forEach { genre ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = genre.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                )
                Text(
                    text = genre.readDuration.milliseconds.toDurationString(context, fallback = ""),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            LinearProgressIndicator(
                progress = { genre.readDuration.toFloat() / genres.first().readDuration },
                modifier = Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {},
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
    }
}

/** A bar for each hour of the day. The busiest one stands out. */
@Composable
fun ReadingHours(durationPerHour: List<Long>) {
    val longest = durationPerHour.max()
    val busiest = durationPerHour.indexOf(longest)
    val formatter = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    fun format(hour: Int) = LocalTime.of(hour % durationPerHour.size, 0).format(formatter)

    Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
        Title(stringResource(MR.strings.label_reading_hours))
        Text(
            text = stringResource(MR.strings.label_busiest_hour, format(busiest), format(busiest + 1)),
            style = MaterialTheme.typography.bodyMedium,
        )
        Column(
            modifier = Modifier.clearAndSetSemantics {},
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                durationPerHour.forEachIndexed { hour, duration ->
                    val color = MaterialTheme.colorScheme.primary
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight((duration.toFloat() / longest).coerceAtLeast(0.04f))
                            .background(
                                color = if (hour == busiest) color else color.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(2.dp),
                            ),
                    )
                }
            }
            Row {
                for (hour in durationPerHour.indices step 6) {
                    Text(
                        text = format(hour),
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
    )
}
