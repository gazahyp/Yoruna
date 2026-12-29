package eu.kanade.tachiyomi.data.updater

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Immutable
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.extension.util.ExtensionInstaller
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.connectivityManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds

/**
 * Downloads a newer version of the app. It belongs to the app and not to a screen, so that the download goes on when
 * the screen closes, and every screen can show how far it is.
 */
@Inject
@SingleIn(AppScope::class)
class AppUpdateDownloader(
    private val context: Context,
    private val network: NetworkHelper,
    private val preferences: BasePreferences,
) {

    val state: StateFlow<State>
        field = MutableStateFlow(State())

    private val lock = Mutex()

    private val folder: File
        get() = context.externalCacheDir ?: context.cacheDir

    private val apkFile: File
        get() = File(folder, "update.apk")

    /** The user stopped this one, so it does not start again by itself. */
    private var cancelledVersion: String? = null

    /** Counts every start and stop, so that a download that ends late does not change what a newer one shows. */
    private val attempt = AtomicInteger()

    fun start(version: String, link: String) = start(version, link, onlyUnmetered = false)

    private fun start(version: String, link: String, onlyUnmetered: Boolean) {
        val current = state.value
        if (current.version == version && current.stage == Stage.Downloading) return
        attempt.incrementAndGet()
        state.value = State(version, Stage.Downloading)
        context.cancelNotification(Notifications.ID_APP_UPDATE_RESULT)
        AppUpdateWorker.start(context, version, link, onlyUnmetered)
    }

    /** Only when the user turned this on, and never with mobile data. */
    fun startAutomatically(version: String, link: String) {
        if (!preferences.autoDownloadAppUpdate.get()) return
        if (version == preferences.skippedAppUpdate.get() || version == cancelledVersion) return
        if (state.value.stage != Stage.Available || context.connectivityManager.isActiveNetworkMetered) return
        start(version, link, onlyUnmetered = true)
    }

    fun cancel() {
        cancelledVersion = state.value.version
        attempt.incrementAndGet()
        AppUpdateWorker.stop(context)
        state.value = State()
    }

    /** Opens the installer of Android, or downloads again when Android cleaned the file up. */
    fun install(version: String, link: String) {
        if (!apkFile.exists()) {
            state.value = State()
            start(version, link)
            return
        }
        context.cancelNotification(Notifications.ID_APP_UPDATE_RESULT)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri(), ExtensionInstaller.APK_MIME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        context.startActivity(intent)
    }

    fun apkUri() = apkFile.getUriCompat(context)

    /** Finds a file that was downloaded before the app closed. */
    suspend fun restore(version: String) {
        if (state.value.stage == Stage.Downloading) return
        val isReady = withContext(Dispatchers.IO) { apkFile.holds(version) }
        state.update {
            when {
                it.stage == Stage.Downloading -> it
                isReady -> State(version, Stage.Downloaded)
                it.stage == Stage.Downloaded -> State()
                else -> it
            }
        }
    }

    /** Removes what is left of an update that is installed by now. */
    suspend fun clear() {
        if (state.value.stage == Stage.Downloading) return
        withContext(Dispatchers.IO) { leftovers().forEach { it.delete() } }
        context.cancelNotification(Notifications.ID_APP_UPDATE_RESULT)
        state.update { if (it.stage == Stage.Downloading) it else State() }
    }

    /** Only for [AppUpdateWorker]. */
    suspend fun download(version: String, link: String) = lock.withLock {
        val mine = attempt.get()
        state.value = State(version, Stage.Downloading)
        try {
            withContext(Dispatchers.IO) {
                if (!apkFile.holds(version)) {
                    val part = File(folder, "update-$version.part")
                    leftovers().filter { it != part }.forEach { it.delete() }
                    fetch(link, part, version)
                    if (!part.holds(version)) {
                        part.delete()
                        throw IOException("The file is not version $version of the app")
                    }
                    if (!part.renameTo(apkFile)) throw IOException("Could not keep the file")
                }
            }
            state.value = State(version, Stage.Downloaded)
        } catch (e: CancellationException) {
            if (attempt.get() == mine) state.value = State()
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            val isFull = folder.usableSpace < MIN_FREE_BYTES
            state.update { it.copy(stage = Stage.Failed, isStorageFull = isFull) }
            throw e
        }
    }

    /** A connection that drops is common on a phone, so try again a few times and go on from where it stopped. */
    private suspend fun fetch(link: String, part: File, version: String) {
        var failures = 0
        var lastTick = 0L
        while (true) {
            try {
                return network.client.downloadTo(link, part) { downloaded, total ->
                    val now = System.currentTimeMillis()
                    if (now - lastTick > 200 || downloaded == total) {
                        lastTick = now
                        state.update {
                            val isShown = it.version == version && it.stage == Stage.Downloading
                            if (isShown) it.copy(downloaded = downloaded, total = total) else it
                        }
                    }
                }
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                if (++failures >= MAX_FAILURES) throw e
                logcat(LogPriority.WARN, e)
                delay(2.seconds * failures)
            }
        }
    }

    private fun leftovers(): List<File> = folder.listFiles().orEmpty().filter {
        it.name == "update.apk" || (it.name.startsWith("update-") && it.extension == "part")
    }

    private fun File.holds(version: String): Boolean {
        if (!exists()) return false
        val info = context.packageManager.getPackageArchiveInfo(path, 0)
        return info?.versionName == version.removePrefix("v")
    }

    @Immutable
    data class State(
        val version: String? = null,
        val stage: Stage = Stage.Available,
        val downloaded: Long = 0,
        /** 0 or less while it is not known. */
        val total: Long = 0,
        /** Why it failed, when trying again would not help. */
        val isStorageFull: Boolean = false,
    ) {
        val progress: Float
            get() = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f

        val percent: Int
            get() = (progress * 100).toInt()
    }

    enum class Stage {
        Available,
        Downloading,
        Downloaded,
        Failed,
    }

    private companion object {
        const val MAX_FAILURES = 4
        const val MIN_FREE_BYTES = 20L * 1024 * 1024
    }
}
