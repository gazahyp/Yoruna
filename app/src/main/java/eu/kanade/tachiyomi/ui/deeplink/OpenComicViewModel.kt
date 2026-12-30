package eu.kanade.tachiyomi.ui.deeplink

import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@AssistedInject
class OpenComicViewModel(
    @Assisted private val uri: String,
    private val openComicFile: OpenComicFile,
) : ViewModel() {

    /** Null while the file is being copied. */
    val result: StateFlow<OpenComicFile.Result?>
        field = MutableStateFlow<OpenComicFile.Result?>(null)

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(uri: String): OpenComicViewModel
    }

    init {
        open()
    }

    fun open() {
        result.value = null
        viewModelScope.launch { result.value = openComicFile(uri.toUri()) }
    }
}
