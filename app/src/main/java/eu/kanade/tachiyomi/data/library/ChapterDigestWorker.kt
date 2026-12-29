package eu.kanade.tachiyomi.data.library

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.zacsweers.metro.Inject
import mihon.app.di.AppGraph
import mihon.core.metro.metroGraph
import tachiyomi.domain.manga.interactor.GetLibraryManga

/** Tells the user about everything that [ChapterDigest] collected. */
class ChapterDigestWorker(context: Context, workerParams: WorkerParameters) : CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject private lateinit var digest: ChapterDigest

    @Inject private lateinit var notifier: LibraryUpdateNotifier

    @Inject private lateinit var getLibraryManga: GetLibraryManga

    override suspend fun doWork(): Result {
        graph.inject(this)
        val found = ChapterDigest.stillNew(digest.take(), getLibraryManga.await())
        if (found.isNotEmpty()) notifier.showDigest(found.map { (item, count) -> item.manga to count })
        return Result.success()
    }
}
