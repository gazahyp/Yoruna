package eu.kanade.tachiyomi.ui.social

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

/** Something that a screen loads when it opens. */
internal sealed interface Loaded<out T> {
    data object Loading : Loaded<Nothing>
    data object Failed : Loaded<Nothing>
    data class Ready<T>(val value: T) : Loaded<T>
}

@Composable
internal fun <T> rememberLoaded(vararg keys: Any?, load: suspend () -> T): State<Loaded<T>> {
    return produceState<Loaded<T>>(initialValue = Loaded.Loading, keys = keys) {
        value = Loaded.Loading
        value = try {
            Loaded.Ready(load())
        } catch (e: CancellationException) {
            // A request that took too long also ends up here, but then this screen is still open
            if (e !is kotlinx.coroutines.TimeoutCancellationException) throw e
            Loaded.Failed
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e)
            Loaded.Failed
        }
    }
}
