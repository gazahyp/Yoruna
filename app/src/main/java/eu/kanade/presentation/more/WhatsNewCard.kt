package eu.kanade.presentation.more

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.KeyboardArrowDown
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/** What changed in every version. The installed version is open, a tap opens the others. */
@Composable
internal fun WhatsNewCard(notes: List<ReleaseNotes>, installedVersion: String) {
    if (notes.isEmpty()) return
    MenuGroup {
        Text(
            text = stringResource(MR.strings.whats_new),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        )
        notes.forEach { VersionNotes(it, isInstalled = it.version == installedVersion) }
    }
}

@Composable
private fun VersionNotes(notes: ReleaseNotes, isInstalled: Boolean) {
    var isOpen by rememberSaveable(notes.version) { mutableStateOf(isInstalled) }
    val turn by animateFloatAsState(targetValue = if (isOpen) 180f else 0f, label = "whatsNewArrow")
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { isOpen = !isOpen }
                .semantics {
                    if (isOpen) {
                        collapse { true.also { isOpen = false } }
                    } else {
                        expand { true.also { isOpen = true } }
                    }
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = notes.version,
                style = MaterialTheme.typography.titleMedium,
            )
            if (isInstalled) {
                Text(
                    text = stringResource(MR.strings.whats_new_this_version),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 10.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Icon(
                imageVector = MaterialSymbols.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(turn),
            )
        }
        AnimatedVisibility(visible = isOpen) {
            ReleaseNotesView(
                version = notes.version,
                sections = notes.sections,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
        }
    }
}
