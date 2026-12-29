package eu.kanade.presentation.manga.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.tachiyomi.ui.social.MyReviews
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Star
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/** Shows the rating of the user for [title] and leads to what other readers think of it. */
@Composable
fun ReviewsRow(title: String, onClick: () -> Unit) {
    val reviews by LocalContext.current.appGraph.myReviews.all.collectAsState()
    val mine = reviews[MyReviews.key(title)]
    TextPreferenceWidget(
        title = stringResource(MR.strings.social_reviews),
        subtitle = if (mine == null) {
            stringResource(MR.strings.social_reviews_summary)
        } else {
            stringResource(MR.strings.review_mine_summary, mine.stars)
        },
        icon = MaterialSymbols.Rounded.Star,
        onPreferenceClick = onClick,
    )
}
