package eu.kanade.presentation.manga.components

import androidx.compose.runtime.Composable
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Group
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

/** Leads to what other readers think of this entry. */
@Composable
fun ReviewsRow(onClick: () -> Unit) {
    TextPreferenceWidget(
        title = stringResource(MR.strings.social_reviews),
        subtitle = stringResource(MR.strings.social_reviews_summary),
        icon = MaterialSymbols.Rounded.Group,
        onPreferenceClick = onClick,
    )
}
