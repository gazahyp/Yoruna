package eu.kanade.tachiyomi.ui.category

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.ui.base.delegate.SecureActivityDelegate
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.authenticate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.LockOpen
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.EmptyScreenAction

/** Asks for the fingerprint or the screen lock, and opens all locked categories at once. */
suspend fun FragmentActivity.openCategoryLock() {
    if (authenticate(title = stringResource(MR.strings.locked_open_title), subtitle = null)) {
        appGraph.categoryLock.open()
    }
}

/** What shows in place of the comics of a locked category. */
@Composable
fun LockedContent(
    stringRes: StringResource,
    modifier: Modifier = Modifier,
    askAtOnce: Boolean = false,
) {
    val activity = LocalActivity.current as? FragmentActivity
    val scope = rememberCoroutineScope()
    if (askAtOnce) {
        LaunchedEffect(activity) {
            if (activity == null) return@LaunchedEffect
            // The question gets lost while the lock of the whole app is still on the screen
            activity.lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED && !activity.isAppLocked() }
            activity.openCategoryLock()
        }
    }
    EmptyScreen(
        stringRes = stringRes,
        modifier = modifier,
        actions = listOf(
            EmptyScreenAction(
                stringRes = MR.strings.locked_open,
                icon = MaterialSymbols.Rounded.LockOpen,
                onClick = { scope.launch { activity?.openCategoryLock() } },
            ),
        ),
    )
}

/** Covers a comic of a locked category, for example when the app comes back from the recent apps. */
@Composable
fun LockedComicScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    Scaffold(
        modifier = modifier,
        topBar = { scrollBehavior ->
            AppBar(title = null, navigateUp = onBack, scrollBehavior = scrollBehavior)
        },
    ) { contentPadding ->
        LockedContent(MR.strings.locked_comic_info, Modifier.padding(contentPadding), askAtOnce = true)
    }
}

private fun FragmentActivity.isAppLocked(): Boolean {
    return appGraph.securityPreferences.useAuthenticator.get() && SecureActivityDelegate.requireUnlock
}
