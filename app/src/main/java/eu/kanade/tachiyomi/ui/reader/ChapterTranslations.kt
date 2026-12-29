package eu.kanade.tachiyomi.ui.reader

import android.content.Context
import dev.icerock.moko.resources.StringResource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.notify
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import mihon.core.metro.AppCoroutineScope
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import java.util.concurrent.ConcurrentHashMap
import mihon.icons.materialsymbols.R as MaterialSymbolsR

/** The chapters that are translated as a whole, one after the other. They go on when the reader closes. */
@Inject
@SingleIn(AppScope::class)
class ChapterTranslations(
    private val context: Context,
    @AppCoroutineScope private val scope: CoroutineScope,
) {
    data class Progress(val done: Int, val total: Int)

    private val mutableRunning = MutableStateFlow(emptyMap<Long, Progress>())

    /** How far each chapter is, by its id. */
    val running = mutableRunning.asStateFlow()

    private val jobs = ConcurrentHashMap<Long, Job>()
    private val turn = Mutex()

    /**
     * Runs [translate], which tells how many pages are done and returns the message for the end.
     *
     * @param title shown in the notification.
     * @param onEnd always runs on the main thread, also when the translation is stopped.
     */
    fun start(
        chapterId: Long,
        title: String,
        pages: Int,
        onEnd: () -> Unit,
        translate: suspend (onProgress: (Int) -> Unit) -> StringResource?,
    ) {
        mutableRunning.update { it + (chapterId to Progress(0, pages)) }
        jobs[chapterId] = scope.launch(Dispatchers.Default) {
            var message: StringResource? = null
            try {
                message = turn.withLock {
                    showProgress(title, 0, pages)
                    translate { done ->
                        mutableRunning.update { it + (chapterId to Progress(done, pages)) }
                        showProgress(title, done, pages)
                    }
                }
            } finally {
                withContext(NonCancellable + Dispatchers.Main) {
                    jobs.remove(chapterId)
                    mutableRunning.update { it - chapterId }
                    if (mutableRunning.value.isEmpty()) {
                        context.cancelNotification(Notifications.ID_CHAPTER_TRANSLATION)
                    }
                    onEnd()
                    message?.let { context.toast(it) }
                }
            }
        }
    }

    fun stop(chapterId: Long) {
        jobs[chapterId]?.cancel()
    }

    fun stopAll() {
        jobs.values.forEach { it.cancel() }
    }

    private fun showProgress(title: String, done: Int, total: Int) {
        context.notify(Notifications.ID_CHAPTER_TRANSLATION, Notifications.CHANNEL_DOWNLOADER_PROGRESS) {
            setSmallIcon(R.drawable.ic_yoruna)
            setContentTitle(context.stringResource(MR.strings.translate_chapter_running))
            setContentText(title)
            setProgress(total, done, false)
            setOngoing(true)
            setOnlyAlertOnce(true)
            addAction(
                MaterialSymbolsR.drawable.rounded_close,
                context.stringResource(MR.strings.action_stop),
                NotificationReceiver.stopTranslationPendingBroadcast(context),
            )
        }
    }
}
