package eu.kanade.tachiyomi.ui.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.data.updater.AppUpdateDownloader
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@AssistedInject
class NewUpdateScreenModel(
    @Assisted private val versionName: String,
    @Assisted private val downloadLink: String,
    private val downloader: AppUpdateDownloader,
    private val preferences: BasePreferences,
) : ViewModel() {

    val download: StateFlow<AppUpdateDownloader.State> = downloader.state
        .map(::ofThisVersion)
        .stateIn(viewModelScope, SharingStarted.Eagerly, ofThisVersion(downloader.state.value))

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(versionName: String, downloadLink: String): NewUpdateScreenModel
    }

    private fun ofThisVersion(state: AppUpdateDownloader.State) =
        if (state.version == versionName) state else AppUpdateDownloader.State(versionName)

    fun startDownload() = downloader.start(versionName, downloadLink)

    fun cancelDownload() = downloader.cancel()

    fun installUpdate() = downloader.install(versionName, downloadLink)

    fun skipUpdate() {
        preferences.skippedAppUpdate.set(versionName)
    }
}
