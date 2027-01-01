package eu.kanade.tachiyomi.data.updater

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import dev.zacsweers.metro.Inject
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.notify
import eu.kanade.tachiyomi.util.system.updaterEnabled
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import mihon.app.di.AppGraph
import mihon.app.di.appGraph
import mihon.core.metro.metroGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.release.interactor.GetApplicationRelease
import tachiyomi.i18n.MR
import java.util.concurrent.TimeUnit

/** Tells the user about a newer version of the app, also when the app was not opened for a while. */
class AppUpdateCheckWorker(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject private lateinit var checker: AppUpdateChecker

    @Inject private lateinit var downloader: AppUpdateDownloader

    @Inject private lateinit var preferences: BasePreferences

    override suspend fun doWork(): Result {
        graph.inject(this)
        val result = try {
            checker.checkForUpdate()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e)
            return Result.retry()
        }
        val version = (result as? GetApplicationRelease.Result.NewUpdate)?.release?.version ?: return Result.success()
        val isKnown = version == preferences.skippedAppUpdate.get() || version == preferences.notifiedAppUpdate.get()
        // The download has a notification of its own
        if (isKnown || downloader.state.value.stage != AppUpdateDownloader.Stage.Available) return Result.success()

        context.notify(Notifications.ID_APP_UPDATE_AVAILABLE, Notifications.CHANNEL_APP_UPDATE) {
            setSmallIcon(R.drawable.ic_yoruna)
            setContentTitle(context.stringResource(MR.strings.app_update_ready, version))
            setContentText(context.stringResource(MR.strings.app_update_ready_summary))
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            setContentIntent(PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE))
            setAutoCancel(true)
        }
        preferences.notifiedAppUpdate.set(version)
        return Result.success()
    }

    companion object {
        private const val TAG = "AppUpdateCheck"
        private const val INTERVAL_HOURS = 12L

        fun setupTask(context: Context, isOn: Boolean = context.appGraph.basePreferences.notifyAppUpdate.get()) {
            if (!isOn || !updaterEnabled) {
                context.workManager.cancelUniqueWork(TAG)
                return
            }
            val request = PeriodicWorkRequestBuilder<AppUpdateCheckWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
                .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                // The app checks by itself while it is open
                .setInitialDelay(INTERVAL_HOURS, TimeUnit.HOURS)
                .build()
            context.workManager.enqueueUniquePeriodicWork(TAG, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
