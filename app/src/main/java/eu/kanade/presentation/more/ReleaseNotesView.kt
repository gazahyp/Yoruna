package eu.kanade.presentation.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/** The notes of a version in the same form as on the release page. */
@Composable
internal fun ReleaseNotesView(
    version: String,
    sections: List<ReleaseNotes.Section>,
    modifier: Modifier = Modifier,
) {
    val hasHeadings = sections.any { it.title != null }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = modifier) {
        if (hasHeadings) {
            Text(
                text = "🌙 YORUNA $version",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        sections.forEach { section ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (section.title != null) {
                    Text(
                        text = section.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                PointList(points = section.points)
            }
        }
        if (hasHeadings) {
            Text(
                text = stringResource(MR.strings.app_author),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
