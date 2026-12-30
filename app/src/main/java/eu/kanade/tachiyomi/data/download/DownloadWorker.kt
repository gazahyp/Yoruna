package eu.kanade.tachiyomi.data.download

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.lifecycle.asFlow
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.activeNetworkState
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import mihon.app.di.AppGraph
import mihon.core.metro.metroGraph
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.i18n.R
import kotlin.time.Duration.Companion.seconds

/**
 * This worker owns the lifecycle of the downloader: it starts the downloader and stops it when the
 * worker is stopped by the system, there's no suitable network available, the queue has to wait for the charger or the
 * space for downloads is used up.
 */
class DownloadWorker(context: Context, workerParams: WorkerParameters) : CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject private lateinit var downloader: Downloader

    @Inject private lateinit var downloadPreferences: DownloadPreferences

    @Inject private lateinit var downloadSpace: DownloadSpace

    init {
        graph.inject(this)
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val notification = applicationContext.notificationBuilder(Notifications.CHANNEL_DOWNLOADER_PROGRESS) {
            setContentTitle(applicationContext.getString(R.string.download_notifier_downloader_title))
            setSmallIcon(android.R.drawable.stat_sys_download)
        }.build()
        return ForegroundInfo(
            Notifications.ID_DOWNLOAD_CHAPTER_PROGRESS,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    override suspend fun doWork(): Result {
        if (!downloader.hasPending()) return Result.failure()

        var issue = findIssue() ?: Issue.Full.takeUnless { downloadSpace.makeRoom() }
        if (issue != null) {
            // Told and planned already when this wait began
            if (inputData.getString(WAITS_FOR) == issue.name) return Result.retry()
            stopDownloader(issue)
            resumeLater(issue)
            return Result.success()
        }

        if (!downloader.start()) return Result.failure()

        var queue = downloader.queueState.value
        try {
            setForegroundSafely()

            while (issue == null && downloader.isRunning) {
                delay(1.seconds)
                val left = downloader.queueState.value
                val finished = queue.filter { it.status == Download.State.DOWNLOADED && it !in left }
                queue = left
                issue = findIssue() ?: Issue.Full.takeUnless { finished.isEmpty() || downloadSpace.makeRoom(finished) }
            }
        } finally {
            // Stopped by WorkManager means already canceled, and taking the lock would then throw instead of stopping
            if (downloader.isRunning && (issue != null || isStopped)) {
                withContext(NonCancellable) { stopDownloader(issue ?: findIssue()) }
            }
        }

        if (issue != null && downloader.hasPending()) resumeLater(issue)
        return Result.success()
    }

    private suspend fun stopDownloader(issue: Issue?) {
        when (issue) {
            null -> downloader.stop()
            Issue.Waiting -> downloader.postpone()
            else -> downloader.stop(applicationContext.getString(issue.text))
        }
    }

    /**
     * Goes on by itself once the connection is back, or the phone charges. It waits behind this run, and any other
     * start replaces it.
     */
    private fun resumeLater(issue: Issue) {
        // Only the user can make more room
        if (issue == Issue.Full) return

        val isWifiOnly = issue == Issue.Waiting || downloadPreferences.downloadOnlyOverWifi.get()
        val constraints = Constraints(
            requiredNetworkType = if (isWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED,
            requiresCharging = issue == Issue.Waiting,
        )
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .addTag(TAG)
            .setInputData(workDataOf(WAITS_FOR to issue.name))
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(applicationContext)
            .enqueueUniqueWork(TAG, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    private fun findIssue(): Issue? {
        val state = applicationContext.activeNetworkState()
        val mustWait = downloadPreferences.downloadOnlyWhileCharging.get() && !(state.isWifi && isPluggedIn())
        downloader.isUrgentOnly.value = mustWait
        return when {
            mustWait && !downloader.hasUrgent -> Issue.Waiting
            !state.isOnline -> Issue.Offline
            downloadPreferences.downloadOnlyOverWifi.get() && !state.isWifi -> Issue.NoWifi
            else -> null
        }
    }

    private fun isPluggedIn(): Boolean {
        val battery = ContextCompat.registerReceiver(
            applicationContext,
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        return battery != null && battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }

    /** Why the downloader can't go on. */
    private enum class Issue(@StringRes val text: Int) {
        Waiting(R.string.download_waiting_for_charger),
        Offline(R.string.download_notifier_no_network),
        NoWifi(R.string.download_notifier_text_only_wifi),
        Full(R.string.download_space_full),
    }

    companion object {
        private const val TAG = "Downloader"
        private const val WAITS_FOR = "waits_for"

        /** Also ends the wait for a connection. */
        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(TAG)
        }

        fun start(context: Context) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .addTag(TAG)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(TAG, ExistingWorkPolicy.REPLACE, request)
        }

        fun isRunningFlow(context: Context): Flow<Boolean> {
            return WorkManager.getInstance(context)
                .getWorkInfosForUniqueWorkLiveData(TAG)
                .asFlow()
                .map { list -> list.count { it.state == WorkInfo.State.RUNNING } == 1 }
        }

        /** Whether the next run waits until the phone charges. */
        fun isWaitingFlow(context: Context): Flow<Boolean> {
            return WorkManager.getInstance(context)
                .getWorkInfosForUniqueWorkLiveData(TAG)
                .asFlow()
                .map { list ->
                    list.any { it.state == WorkInfo.State.ENQUEUED && it.constraints.requiresCharging() }
                }
        }
    }
}
