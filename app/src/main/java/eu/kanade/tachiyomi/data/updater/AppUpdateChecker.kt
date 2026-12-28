package eu.kanade.tachiyomi.data.updater

import androidx.compose.runtime.Immutable
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.util.system.isFossBuildType
import eu.kanade.tachiyomi.util.system.isNightlyBuildType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import tachiyomi.domain.release.interactor.GetApplicationRelease
import tachiyomi.domain.release.model.Release

@Inject
@SingleIn(AppScope::class)
class AppUpdateChecker(
    private val getApplicationRelease: GetApplicationRelease,
    private val downloader: AppUpdateDownloader,
) {

    /** The newer version found by the last check, or null. The library shows an icon for it. */
    val available: StateFlow<Release?>
        field = MutableStateFlow<Release?>(null)

    /** How the last check ended, or that one is running now. The About page shows it. */
    val status: StateFlow<Status>
        field = MutableStateFlow(Status())

    /** Elapsed realtime of the last check that ended. Kept here, since the activity may be recreated during a check. */
    var lastCheck: Long? = null

    suspend fun checkForUpdate(forceCheck: Boolean = false): GetApplicationRelease.Result {
        // Disable app update checks for older Android versions that we're going to drop support for
        // if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        //     return GetApplicationRelease.Result.OsTooOld
        // }

        val before = status.value
        status.value = before.copy(stage = Stage.Checking)
        val result = try {
            check(forceCheck)
        } catch (e: CancellationException) {
            status.value = before
            throw e
        } catch (e: Exception) {
            status.value = Status(Stage.Failed, System.currentTimeMillis())
            throw e
        }
        val stage = when (result) {
            is GetApplicationRelease.Result.NewUpdate -> Stage.Available
            is GetApplicationRelease.Result.NoNewUpdate -> Stage.Latest
            is GetApplicationRelease.Result.OsTooOld -> Stage.Unsupported
        }
        status.value = Status(stage, System.currentTimeMillis())
        return result
    }

    private suspend fun check(forceCheck: Boolean): GetApplicationRelease.Result {
        return withContext(Dispatchers.IO) {
            val result = getApplicationRelease.await(
                GetApplicationRelease.Arguments(
                    isFossBuildType,
                    isNightlyBuildType,
                    BuildConfig.COMMIT_COUNT.toInt(),
                    BuildConfig.VERSION_NAME,
                    GITHUB_REPO,
                    forceCheck,
                ),
            )

            val release = (result as? GetApplicationRelease.Result.NewUpdate)?.release
            available.value = release
            if (release != null) {
                downloader.restore(release.version)
                downloader.startAutomatically(release.version, release.downloadLink)
            } else {
                downloader.clear()
            }
            result
        }
    }

    /** @property checkedAt when the last check ended, in milliseconds since 1970, or 0 when there was none. */
    @Immutable
    data class Status(val stage: Stage = Stage.Unknown, val checkedAt: Long = 0)

    enum class Stage { Unknown, Checking, Latest, Available, Unsupported, Failed }
}

const val GITHUB_REPO = "gazahyp/Yoruna"

val RELEASE_TAG: String by lazy {
    if (isNightlyBuildType) {
        "r${BuildConfig.COMMIT_COUNT}"
    } else {
        "v${BuildConfig.VERSION_NAME}"
    }
}

val RELEASE_URL = "https://github.com/$GITHUB_REPO/releases/tag/$RELEASE_TAG"
