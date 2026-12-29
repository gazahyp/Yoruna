package eu.kanade.tachiyomi.ui.social

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.presentation.util.Screen
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.CollectionsBookmark
import mihon.icons.materialsymbols.rounded.Explore
import mihon.icons.materialsymbols.rounded.Favorite
import mihon.icons.materialsymbols.rounded.Folder
import mihon.icons.materialsymbols.rounded.Group
import mihon.icons.materialsymbols.rounded.Image
import mihon.icons.materialsymbols.rounded.Person
import mihon.icons.materialsymbols.rounded.Search
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ListGroupHeader
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

/** Everything that the user can do together with others. */
class SocialScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val receiver = rememberReceiver()
        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.social_title),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(contentPadding)
                    .imePadding(),
            ) {
                NameField(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                ListGroupHeader(text = stringResource(MR.strings.social_group_share))
                TextPreferenceWidget(
                    title = stringResource(MR.strings.social_profile_card),
                    subtitle = stringResource(MR.strings.social_profile_card_summary),
                    icon = MaterialSymbols.Rounded.Person,
                    onPreferenceClick = { navigator.push(ProfileCardScreen()) },
                )
                TextPreferenceWidget(
                    title = stringResource(MR.strings.social_list),
                    subtitle = stringResource(MR.strings.social_list_summary),
                    icon = MaterialSymbols.Rounded.CollectionsBookmark,
                    onPreferenceClick = { navigator.push(ShareListScreen()) },
                )
                TextPreferenceWidget(
                    title = stringResource(MR.strings.social_taste),
                    subtitle = stringResource(MR.strings.social_taste_summary),
                    icon = MaterialSymbols.Rounded.Favorite,
                    onPreferenceClick = { navigator.push(TasteScreen()) },
                )
                ListGroupHeader(text = stringResource(MR.strings.social_group_receive))
                TextPreferenceWidget(
                    title = stringResource(MR.strings.social_scan),
                    subtitle = stringResource(MR.strings.social_scan_summary),
                    icon = MaterialSymbols.Rounded.Search,
                    onPreferenceClick = receiver.scan,
                )
                TextPreferenceWidget(
                    title = stringResource(MR.strings.social_pick_qr),
                    subtitle = stringResource(MR.strings.social_pick_qr_summary),
                    icon = MaterialSymbols.Rounded.Image,
                    onPreferenceClick = receiver.pickPicture,
                )
                TextPreferenceWidget(
                    title = stringResource(MR.strings.social_open_file),
                    subtitle = stringResource(MR.strings.social_open_file_summary),
                    icon = MaterialSymbols.Rounded.Folder,
                    onPreferenceClick = receiver.openFile,
                )
                ListGroupHeader(text = "AniList")
                TextPreferenceWidget(
                    title = stringResource(MR.strings.social_friends),
                    subtitle = stringResource(MR.strings.social_friends_summary),
                    icon = MaterialSymbols.Rounded.Group,
                    onPreferenceClick = { navigator.push(FriendsScreen()) },
                )
            }
        }
    }
}
