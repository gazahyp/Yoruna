package tachiyomi.presentation.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.service.CategoryLock
import tachiyomi.domain.updates.interactor.GetUpdates

@Inject
class WidgetManager(
    private val getUpdates: GetUpdates,
    private val securityPreferences: SecurityPreferences,
    private val categoryLock: CategoryLock,
    private val continueReading: ContinueReading,
) {

    /** @param isAppVisible whether the app is on the screen, where it covers the widgets. */
    context(context: Context)
    fun init(scope: CoroutineScope, isAppVisible: Flow<Boolean>) {
        scope.launch(Dispatchers.Default) {
            val manager = GlanceAppWidgetManager(context)
            val placed = (updatesWidgets + readingWidgets).filter { manager.getGlanceIds(it.javaClass).isNotEmpty() }
            placedWidgets.update { it + placed.map { widget -> widget.javaClass } }
        }

        val updates = combine(
            getUpdates.subscribe(read = false, after = BaseUpdatesGridGlanceWidget.DateLimit),
            categoryLock.locked,
        ) { updates, locked -> locked.visible(updates) { it.mangaId }.map { it.chapterId }.toSet() }
        scope.keepUpdated(updatesWidgets, updates)

        // Every page that is read changes this, so it waits until the reader is closed
        val reading = isAppVisible.distinctUntilChanged()
            .whileTrue(continueReading.subscribe(), isWanted = { isVisible -> !isVisible })
        scope.keepUpdated(readingWidgets, reading)
    }

    /** Draws [widgets] again when [content] changes, but only watches it while one of them is on the home screen. */
    context(context: Context)
    private fun CoroutineScope.keepUpdated(widgets: List<GlanceAppWidget>, content: Flow<Any?>) {
        val types = widgets.map { it.javaClass }
        placedWidgets
            .map { placed -> types.any { it in placed } }
            .distinctUntilChanged()
            .whileTrue(combine(content, securityPreferences.useAuthenticator.changes(), ::Pair))
            .distinctUntilChanged()
            .onEach {
                try {
                    widgets.forEach { it.updateAll(context) }
                } catch (e: Exception) {
                    this@WidgetManager.logcat(LogPriority.ERROR, e) { "Failed to update widget" }
                }
            }
            .flowOn(Dispatchers.Default)
            .launchIn(this)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> Flow<Boolean>.whileTrue(content: Flow<T>, isWanted: (Boolean) -> Boolean = { it }): Flow<T> {
        return flatMapLatest { if (isWanted(it)) content else emptyFlow() }
    }

    companion object {
        private val updatesWidgets: List<GlanceAppWidget>
            get() = listOf(UpdatesGridGlanceWidget(), UpdatesGridCoverScreenGlanceWidget())

        private val readingWidgets: List<GlanceAppWidget>
            get() = listOf(ContinueReadingGlanceWidget())

        private val placedWidgets = MutableStateFlow(emptySet<Class<out GlanceAppWidget>>())

        internal fun onWidgetEnabled(widget: GlanceAppWidget) {
            placedWidgets.update { it + widget.javaClass }
        }

        internal fun onWidgetDisabled(widget: GlanceAppWidget) {
            placedWidgets.update { it - widget.javaClass }
        }
    }
}
