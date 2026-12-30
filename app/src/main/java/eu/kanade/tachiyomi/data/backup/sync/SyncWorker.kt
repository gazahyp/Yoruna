package eu.kanade.tachiyomi.data.backup.sync

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.zacsweers.metro.Inject
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.tachiyomi.data.backup.BackupDecoder
import eu.kanade.tachiyomi.data.backup.BackupNotifier
import eu.kanade.tachiyomi.data.backup.create.BackupCreator
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreWorker
import eu.kanade.tachiyomi.data.backup.restore.BackupRestorer
import eu.kanade.tachiyomi.data.backup.restore.RestoreOptions
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.app.di.AppGraph
import mihon.app.di.appGraph
import mihon.core.metro.metroGraph
import okio.HashingSource
import okio.blackholeSink
import okio.buffer
import okio.source
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.backup.service.BackupPreferences
import tachiyomi.domain.manga.interactor.GetFavorites
import tachiyomi.i18n.MR
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Keeps the library, the history, the journal, the categories, and the status and review of each comic the same on
 * several phones through one file that they share, such as in Google Drive: what the other phones wrote is merged into
 * this phone, and the result is written back.
 */
class SyncWorker(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject private lateinit var restorerFactory: BackupRestorer.Factory

    @Inject private lateinit var creatorFactory: BackupCreator.Factory

    @Inject private lateinit var notifier: BackupNotifier

    @Inject private lateinit var preferences: BackupPreferences

    @Inject private lateinit var backupDecoder: BackupDecoder

    @Inject private lateinit var getFavorites: GetFavorites

    @Inject private lateinit var updateManga: UpdateManga

    @Inject private lateinit var comicMarks: ComicMarks

    override suspend fun doWork(): Result {
        graph.inject(this)
        val shared = preferences.syncFile.get().takeIf { it.isNotEmpty() }?.toUri() ?: return Result.success()
        if (BackupRestoreWorker.isRunning(context.workManager)) return Result.retry()
        val isManual = inputData.getBoolean(IS_MANUAL, false)
        setForegroundSafely()

        return try {
            withContext(Dispatchers.IO) { lock.withLock { sync(shared) } }
            preferences.lastSyncTimestamp.set(System.currentTimeMillis())
            preferences.lastSyncFailed.set(false)
            if (isManual) withContext(Dispatchers.Main) { context.toast(MR.strings.sync_done) }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            preferences.lastSyncFailed.set(true)
            if (isManual) withContext(Dispatchers.Main) { context.toast(MR.strings.sync_failed) }
            Result.failure()
        } finally {
            context.cancelNotification(Notifications.ID_RESTORE_PROGRESS)
        }
    }

    private suspend fun sync(shared: Uri) {
        val now = System.currentTimeMillis()
        val last = SyncedLibrary.load(context)
        var removed = last.removedUntil(now, getFavorites.await())
        val ownMarks = comicMarks.get()
        var marks = SyncedMarks(last.marks).changedUntil(now, ownMarks)
        val folder = File(context.cacheDir, "sync").apply { mkdirs() }
        val received = File(folder, "received.tachibk")
        val merged = File(folder, "merged.tachibk")
        try {
            val input = context.contentResolver.openInputStream(shared) ?: throw IOException("No sync file")
            input.use { from -> received.outputStream().use { from.copyTo(it) } }
            // A new file is still empty
            if (received.length() > 0 && received.hash() != preferences.lastSyncWritten.get()) {
                val metadata = try {
                    backupDecoder.decodeMetadata(received.toUri())
                } catch (e: IOException) {
                    // Only half there, since this phone was stopped while it wrote. Otherwise it's from another phone.
                    if (!preferences.syncWriting.get()) throw e
                    null
                }
                if (metadata != null) {
                    removed += metadata.backup.backupRemovedTitles
                    getFavorites.await().filter { removed.includes(it) }
                        .forEach { updateManga.awaitUpdateFavorite(it.id, false) }
                    restorerFactory.create(notifier, isSync = true)
                        .restore(received.toUri(), RESTORED) { removed.includes(it) }
                    context.cancelNotification(Notifications.ID_RESTORE_COMPLETE)
                    // A clock that goes wrong on one phone must not win forever
                    marks += metadata.backup.backupMarks.map { it.copy(time = it.time.coerceAtMost(now)) }
                    comicMarks.set(marks, before = ownMarks)
                }
            }

            merged.delete()
            merged.createNewFile()
            val favorites = getFavorites.await()
            removed = removed.cleaned(now, favorites)
            marks = marks.cleaned(now)
            creatorFactory.create(isAutoBackup = false)
                .backup(merged.toUri(), WRITTEN, removed.toList(), marks.toList())

            if (write(merged, shared)) SyncedLibrary.of(favorites, removed, marks).save(context)
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun write(merged: File, shared: Uri): Boolean {
        // Someone chose another file or stopped in the meantime
        if (preferences.syncFile.get() != shared.toString()) return false
        preferences.syncWriting.set(true)
        val output = context.contentResolver.openOutputStream(shared, "wt") ?: throw IOException("No sync file")
        output.use { to -> merged.inputStream().use { it.copyTo(to) } }
        preferences.lastSyncWritten.set(merged.hash())
        preferences.syncWriting.set(false)
        return true
    }

    private fun File.hash(): String = HashingSource.sha256(source()).use { hashing ->
        hashing.buffer().readAll(blackholeSink())
        hashing.hash.hex()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return ForegroundInfo(
            Notifications.ID_RESTORE_PROGRESS,
            notifier.showRestoreProgress(sync = true).build(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    companion object {
        private val lock = Mutex()

        // The settings of a phone stay its own, and its pictures would make every sync slow
        private val RESTORED = RestoreOptions(appSettings = false, sourceSettings = false, pictures = false)
        private val WRITTEN = BackupOptions(appSettings = false, sourceSettings = false, pictures = false)

        /** Starts to sync with [file], which the user just picked, or stops when it is null. */
        fun setFile(context: Context, file: Uri?) {
            val preferences = context.appGraph.backupPreferences
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            val old = preferences.syncFile.get()
            if (old.isNotEmpty() && old != file?.toString()) {
                try {
                    context.contentResolver.releasePersistableUriPermission(old.toUri(), flags)
                } catch (e: SecurityException) {
                    logcat(LogPriority.WARN, e)
                }
            }
            if (file != null) context.contentResolver.takePersistableUriPermission(file, flags)
            preferences.syncFile.set(file?.toString().orEmpty())
            SyncedLibrary.forget(context)
            preferences.lastSyncWritten.delete()
            preferences.syncWriting.delete()
            preferences.lastSyncTimestamp.delete()
            preferences.lastSyncFailed.delete()
            setupTask(context)
            if (file != null) startNow(context, isManual = true)
        }

        fun setupTask(context: Context, isAutomatic: Boolean? = null) {
            val preferences = context.appGraph.backupPreferences
            if (preferences.syncFile.get().isEmpty() || !(isAutomatic ?: preferences.syncAutomatically.get())) {
                context.workManager.cancelUniqueWork(TAG_AUTO)
                return
            }
            val request = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS, 30, TimeUnit.MINUTES)
                .setInitialDelay(6, TimeUnit.HOURS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                .setConstraints(CONNECTED)
                .build()
            context.workManager.enqueueUniquePeriodicWork(TAG_AUTO, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        /** Gets the progress of the other phones when the app opens. */
        fun onAppOpened(context: Context) {
            // Left over from syncing with an iPhone
            File(context.filesDir, "sync_iphone.json").delete()
            val preferences = context.appGraph.backupPreferences
            val isDue = System.currentTimeMillis() - preferences.lastSyncTimestamp.get() > OPEN_PAUSE
            if (preferences.syncFile.get().isNotEmpty() && preferences.syncAutomatically.get() && isDue) {
                startNow(context, isManual = false)
            }
        }

        /** Hands over what was just read. The delay lets short trips to another app pass. */
        fun onAppHidden(context: Context) {
            val preferences = context.appGraph.backupPreferences
            if (preferences.syncFile.get().isEmpty() || !preferences.syncAutomatically.get()) return
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setInitialDelay(1, TimeUnit.MINUTES)
                .setConstraints(CONNECTED)
                .build()
            context.workManager.enqueueUniqueWork(TAG_HIDDEN, ExistingWorkPolicy.REPLACE, request)
        }

        fun startNow(context: Context, isManual: Boolean) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setInputData(workDataOf(IS_MANUAL to isManual))
                .setConstraints(if (isManual) Constraints.NONE else CONNECTED)
                .build()
            val policy = if (isManual) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
            context.workManager.enqueueUniqueWork(TAG_NOW, policy, request)
        }

        fun stop(context: Context) {
            context.workManager.cancelUniqueWork(TAG_NOW)
            context.workManager.cancelUniqueWork(TAG_HIDDEN)
        }

        private val CONNECTED = Constraints(requiredNetworkType = NetworkType.CONNECTED)
        private const val OPEN_PAUSE = 5 * 60_000L
        private const val TAG_AUTO = "Sync"
        private const val TAG_NOW = "Sync:now"
        private const val TAG_HIDDEN = "Sync:hidden"
        private const val IS_MANUAL = "is_manual"
    }
}
