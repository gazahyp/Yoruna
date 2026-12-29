package eu.kanade.tachiyomi.ui.social

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.more.settings.widget.SwitchPreferenceWidget
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Book
import mihon.icons.materialsymbols.rounded.Crop
import mihon.icons.materialsymbols.rounded.Image
import mihon.icons.materialsymbols.rounded.Photo
import mihon.icons.materialsymbols.rounded.Public
import mihon.icons.materialsymbols.roundedfilled.VisibilityOff
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ListGroupHeader
import tachiyomi.presentation.core.i18n.stringResource

/** Everything that can be shared, in one place. An action that is null does not fit here and is not shown. */
@Composable
fun ShareSheet(
    manga: Manga,
    onDismissRequest: () -> Unit,
    onComicLink: (() -> Unit)?,
    onCard: () -> Unit,
    onCover: (() -> Unit)? = null,
    onChapterLink: (() -> Unit)? = null,
    onPage: (() -> Unit)? = null,
    onPanel: (() -> Unit)? = null,
) {
    val secretManga = LocalContext.current.appGraph.secretManga
    val isSecret by remember(manga.id) { secretManga.changes(manga) }.collectAsState(manga in secretManga)

    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(vertical = 8.dp),
        ) {
            ListGroupHeader(text = stringResource(MR.strings.share_comic))
            ShareItem(
                MR.strings.social_comic_card,
                MaterialSymbols.Rounded.Photo,
                MR.strings.social_comic_card_summary,
                onCard,
            )
            ShareItem(MR.strings.share_cover, MaterialSymbols.Rounded.Image, onClick = onCover)
            ShareItem(MR.strings.share_comic_link, MaterialSymbols.Rounded.Public, onClick = onComicLink)
            if (onPage != null || onPanel != null) {
                ListGroupHeader(text = stringResource(MR.strings.share_page))
                ShareItem(MR.strings.share_panel, MaterialSymbols.Rounded.Crop, MR.strings.share_panel_summary, onPanel)
                ShareItem(MR.strings.share_whole_page, MaterialSymbols.Rounded.Image, onClick = onPage)
            }
            if (onChapterLink != null) {
                ListGroupHeader(text = stringResource(MR.strings.share_chapter))
                ShareItem(MR.strings.share_chapter_link, MaterialSymbols.Rounded.Book, onClick = onChapterLink)
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SwitchPreferenceWidget(
                title = stringResource(MR.strings.secret_comic),
                subtitle = stringResource(MR.strings.secret_comic_summary),
                icon = MaterialSymbols.RoundedFilled.VisibilityOff,
                checked = isSecret,
                onCheckedChanged = { secretManga.set(manga, it) },
            )
        }
    }
}

@Composable
private fun ShareItem(
    title: StringResource,
    icon: ImageVector,
    subtitle: StringResource? = null,
    onClick: (() -> Unit)?,
) {
    if (onClick == null) return
    TextPreferenceWidget(
        title = stringResource(title),
        subtitle = subtitle?.let { stringResource(it) },
        icon = icon,
        onPreferenceClick = onClick,
    )
}
