package eu.kanade.tachiyomi.data.updater

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.text.format.Formatter
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.NotificationHandler
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.notify
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mihon.app.di.AppGraph
import mihon.core.metro.metroGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import kotlin.time.Duration.Companion.seconds

/** Keeps [AppUpdateDownloader] going while the app is in the background, with a notification that shows how far it is. */
class AppUpdateWorker(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject private lateinit var downloader: AppUpdateDownloader

    private val version = inputData.getString(VERSION).orEmpty()

    override suspend fun doWork(): Result = coroutineScope {
        graph.inject(this@AppUpdateWorker)
        val link = inputData.getString(LINK) ?: return@coroutineScope Result.failure()
        setForegroundSafely()

        val progress = launch {
            downloader.state.collect {
                if (it.version == version && it.stage == AppUpdateDownloader.Stage.Downloading) {
                    context.notify(Notifications.ID_APP_UPDATE_PROGRESS, progressNotification(it))
                }
                delay(1.seconds)
            }
        }
        try {
            downloader.download(version, link)
            progress.cancelAndJoin()
            context.notify(Notifications.ID_APP_UPDATE_RESULT, Notifications.CHANNEL_COMMON) {
                setSmallIcon(android.R.drawable.stat_sys_download_done)
                setContentTitle(context.stringResource(MR.strings.app_update_downloaded, version))
                setContentText(context.stringResource(MR.strings.app_update_downloaded_summary))
                setContentIntent(NotificationHandler.installApkPendingActivity(context, downloader.apkUri()))
                setAutoCancel(true)
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            context.notify(Notifications.ID_APP_UPDATE_RESULT, Notifications.CHANNEL_COMMON) {
                setSmallIcon(R.drawable.ic_yoruna)
                setContentTitle(context.stringResource(MR.strings.app_update_ready, version))
                setContentText(context.stringResource(MR.strings.app_update_failed))
                setContentIntent(openApp())
                setAutoCancel(true)
            }
            Result.failure()
        } finally {
            progress.cancel()
            context.cancelNotification(Notifications.ID_APP_UPDATE_PROGRESS)
        }
    }

    override suspend fun getForegroundInfo() = ForegroundInfo(
        Notifications.ID_APP_UPDATE_PROGRESS,
        progressNotification(AppUpdateDownloader.State(version)),
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
    )

    private fun progressNotification(state: AppUpdateDownloader.State): Notification {
        return context.notificationBuilder(Notifications.CHANNEL_COMMON) {
            setSmallIcon(android.R.drawable.stat_sys_download)
            setContentTitle(context.stringResource(MR.strings.app_update_downloading, version))
            if (state.total > 0) {
                setContentText(
                    context.stringResource(
                        MR.strings.app_update_progress,
                        Formatter.formatShortFileSize(context, state.downloaded),
                        Formatter.formatShortFileSize(context, state.total),
                    ),
                )
            }
            setProgress(100, state.percent, state.total <= 0)
            setContentIntent(openApp())
            setOnlyAlertOnce(true)
            setOngoing(true)
            addAction(
                R.drawable.ic_yoruna,
                context.stringResource(MR.strings.action_cancel),
                context.workManager.createCancelPendingIntent(id),
            )
        }.build()
    }

    private fun openApp(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        private const val TAG = "AppUpdate"
        private const val VERSION = "version"
        private const val LINK = "link"

        fun start(context: Context, version: String, link: String, onlyUnmetered: Boolean) {
            val network = if (onlyUnmetered) NetworkType.UNMETERED else NetworkType.NOT_REQUIRED
            val request = OneTimeWorkRequestBuilder<AppUpdateWorker>()
                .setConstraints(Constraints(requiredNetworkType = network))
                .setInputData(workDataOf(VERSION to version, LINK to link))
                .build()
            context.workManager.enqueueUniqueWork(TAG, ExistingWorkPolicy.REPLACE, request)
        }

        fun stop(context: Context) {
            context.workManager.cancelUniqueWork(TAG)
        }
    }
}
