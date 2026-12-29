package eu.kanade.tachiyomi.ui.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

/** The last pages that the user saw, before they go on. */
@Composable
fun StoryDialog(story: StorySoFar.Story, onDismissRequest: () -> Unit, onRead: () -> Unit = onDismissRequest) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(MR.strings.story_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(
                        MR.strings.story_info,
                        pluralStringResource(MR.plurals.day, story.days, story.days),
                        story.chapterName,
                    ),
                )
                story.pictures.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { picture ->
                            AsyncImage(
                                model = picture,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .then(
                                        if (pair.size == 1) {
                                            Modifier.heightIn(max = 280.dp)
                                        } else {
                                            Modifier.aspectRatio(2f / 3f)
                                        },
                                    )
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onRead) { Text(stringResource(MR.strings.story_go_on)) }
        },
    )
}
