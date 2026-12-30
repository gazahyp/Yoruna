package eu.kanade.tachiyomi.ui.reader.viewer

import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences.OneHandedMode
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.DisabledNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.EdgeNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.KindlishNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.LNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.RightAndLeftNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.ThumbNavigation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import tachiyomi.core.common.preference.Preference

/**
 * Common configuration for all viewers.
 */
abstract class ViewerConfig(readerPreferences: ReaderPreferences, private val scope: CoroutineScope) {

    var imagePropertyChangedListener: (() -> Unit)? = null

    var navigationModeChangedListener: (() -> Unit)? = null

    var tappingInverted = ReaderPreferences.TappingInvertMode.NONE
    var longTapEnabled = true
    var usePageTransitions = false
    var doubleTapAnimDuration = 500
    var volumeKeysEnabled = false
    var volumeKeysInverted = false
    var alwaysShowChapterTransition = true
    var navigationMode = 0
        protected set
    private var oneHandedMode = readerPreferences.oneHandedMode.get()

    var forceNavigationOverlay = false

    var navigationOverlayOnStart = false

    var dualPageSplit = false
        protected set

    var dualPageInvert = false
        protected set

    var dualPageRotateToFit = false
        protected set

    var dualPageRotateToFitInvert = false
        protected set

    abstract var navigator: ViewerNavigation
        protected set

    init {
        readerPreferences.readWithLongTap
            .register({ longTapEnabled = it })

        readerPreferences.pageTransitions
            .register({ usePageTransitions = it })

        readerPreferences.doubleTapAnimSpeed
            .register({ doubleTapAnimDuration = it })

        readerPreferences.readWithVolumeKeys
            .register({ volumeKeysEnabled = it })

        readerPreferences.readWithVolumeKeysInverted
            .register({ volumeKeysInverted = it })

        // The pages ask for the translation themselves when they are shown again
        readerPreferences.translatePages
            .register({}, { imagePropertyChangedListener?.invoke() })
        readerPreferences.translateTo
            .register({}, { imagePropertyChangedListener?.invoke() })
        readerPreferences.translateFrom
            .register({}, { imagePropertyChangedListener?.invoke() })
        readerPreferences.translateEngine
            .register({}, { imagePropertyChangedListener?.invoke() })
        readerPreferences.translateTextSize
            .register({}, { imagePropertyChangedListener?.invoke() })

        readerPreferences.translateGlossary
            .register({}, { imagePropertyChangedListener?.invoke() })

        readerPreferences.alwaysShowChapterTransition
            .register({ alwaysShowChapterTransition = it })

        readerPreferences.oneHandedMode.changes()
            .drop(1)
            .onEach {
                oneHandedMode = it
                updateNavigation(navigationMode)
            }
            .launchIn(scope)

        forceNavigationOverlay = readerPreferences.showNavigationOverlayNewUser.get()
        if (forceNavigationOverlay) {
            readerPreferences.showNavigationOverlayNewUser.set(false)
        }

        readerPreferences.showNavigationOverlayOnStart
            .register({ navigationOverlayOnStart = it })
    }

    protected abstract fun defaultNavigation(): ViewerNavigation

    /** Uses the zones to tap of [navigationMode], or those for one hand unless there are none at all. */
    fun updateNavigation(navigationMode: Int) {
        navigator = when {
            navigationMode == 5 -> DisabledNavigation()
            oneHandedMode != OneHandedMode.OFF -> ThumbNavigation(isLeft = oneHandedMode == OneHandedMode.LEFT)
            navigationMode == 1 -> LNavigation()
            navigationMode == 2 -> KindlishNavigation()
            navigationMode == 3 -> EdgeNavigation()
            navigationMode == 4 -> RightAndLeftNavigation()
            else -> defaultNavigation()
        }
        navigationModeChangedListener?.invoke()
    }

    fun <T> Preference<T>.register(
        valueAssignment: (T) -> Unit,
        onChanged: (T) -> Unit = {},
    ) {
        changes()
            .onEach { valueAssignment(it) }
            .distinctUntilChanged()
            .onEach { onChanged(it) }
            .launchIn(scope)
    }
}
