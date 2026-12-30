package eu.kanade.tachiyomi.data.download

import com.hippo.unifile.UniFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.data.download.model.Download
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.history.repository.HistoryRepository
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.domain.storage.service.StorageManager
import tachiyomi.source.local.isLocal
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Keeps the downloads within the space that the user gave them, by deleting the read chapters of the library that were
 * opened longest ago. Chapters that aren't read yet always stay.
 */
@Inject
@SingleIn(AppScope::class)
class DownloadSpace(
    private val storageManager: StorageManager,
    private val downloadPreferences: DownloadPreferences,
    private val downloadManager: DownloadManager,
    private val provider: DownloadProvider,
    private val sourceManager: SourceManager,
    private val getLibraryManga: GetLibraryManga,
    private val getChaptersByMangaId: GetChaptersByMangaId,
    private val historyRepository: HistoryRepository,
) {
    private val lock = Mutex()

    /** What was counted last, since looking at every file takes a while. */
    private var used: Long? = null

    /**
     * Deletes read chapters if the downloads take more than the limit.
     *
     * @param finished the chapters that were downloaded since the last time.
     * @return whether there is room for more chapters.
     */
    suspend fun makeRoom(finished: List<Download> = emptyList()): Boolean {
        val limit = downloadPreferences.downloadSpaceLimit.get() * GIGABYTE
        return lock.withLock {
            if (limit <= 0) {
                used = null
                return@withLock true
            }
            try {
                withContext(Dispatchers.IO) { fit(limit, finished) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                logcat(LogPriority.ERROR, e) { "Can't tell how much space the downloads take" }
                true
            }
        }
    }

    private suspend fun fit(limit: Long, finished: List<Download>): Boolean {
        val last = used
        var total = if (last == null) count() else last + finished.sumOf { it.bytes() }
        // The user may have deleted something since
        if (last != null && total > limit) total = count()
        // Some more than needed, so that this doesn't come back after every chapter
        if (total > limit) total -= deleteRead(total - limit / 10 * 9)
        used = total
        return total <= limit
    }

    private suspend fun count(): Long = coroutineScope {
        val reading = Dispatchers.IO.limitedParallelism(4)
        val sources = storageManager.getDownloadsDirectory()?.listFiles().orEmpty().filter { it.isDirectory }
        sources.flatMap { it.listFiles().orEmpty().asList() }
            .map { comic -> async(reading) { comic.bytes() } }
            .awaitAll()
            .sum()
    }

    private suspend fun Download.bytes(): Long =
        provider.findChapterDir(chapter.name, chapter.scanlator, chapter.url, manga.title, source)?.bytes() ?: 0

    /** @return how many of the wanted [bytes] got free. */
    private suspend fun deleteRead(bytes: Long): Long {
        val now = Clock.System.now()
        val chosen = mutableListOf<ReadChapter>()
        var free = 0L
        for (item in findReadChapters().inDeleteOrder(now)) {
            if (free >= bytes) break
            val (name, scanlator, url) = with(item.chapter) { Triple(name, scanlator, url) }
            val source = sourceManager.getOrStub(item.manga.source)
            val file = provider.findChapterDir(name, scanlator, url, item.manga.title, source) ?: continue
            // Someone who just downloaded a read chapter wants to read it again
            if (now - Instant.fromEpochMilliseconds(file.lastModified()) < KEPT_FOR) continue
            chosen += item
            free += file.bytes()
        }
        chosen.groupBy { it.manga }.forEach { (manga, items) ->
            downloadManager.deleteChapters(items.map { it.chapter }, manga, sourceManager.getOrStub(manga.source))
        }
        return free
    }

    private suspend fun findReadChapters(): List<ReadChapter> {
        val comics = getLibraryManga.await().map { it.manga }.distinctBy { it.id }.filterNot { it.isLocal() }
        val counts = downloadManager.getDownloadCounts(comics)
        // In parts, because older phones can't look up more than about a thousand comics at once
        return comics.filter { (counts[it.id] ?: 0) > 0 }.chunked(500).flatMap { part ->
            val histories = historyRepository.getHistoryByMangaIds(part.map { it.id })
            part.flatMap { manga ->
                val readAt = histories[manga.id].orEmpty().associate { it.chapterId to it.readAt }
                val read = getChaptersByMangaId.await(manga.id).filter { it.read }
                val downloaded = downloadManager.getDownloadedChapterIds(read, manga)
                downloadManager.getChaptersToDelete(read.filter { it.id in downloaded }, manga)
                    .map { ReadChapter(manga, it, readAt[it.id]) }
            }
        }
    }
}

/** @param readAt null if the chapter was only marked as read. */
internal class ReadChapter(val manga: Manga, val chapter: Chapter, val readAt: Instant?)

/** What was read longest ago comes first. The latest chapters stay, since the user may still go back to them. */
internal fun List<ReadChapter>.inDeleteOrder(now: Instant): List<ReadChapter> =
    filter { it.readAt == null || now - it.readAt >= KEPT_FOR }
        .sortedWith(compareBy<ReadChapter> { it.readAt }.thenByDescending { it.chapter.sourceOrder })

/** The size of a file, or of everything in a folder. */
internal fun UniFile.bytes(): Long {
    return if (isDirectory) listFiles().orEmpty().sumOf { it.bytes() } else length().coerceAtLeast(0)
}

private val KEPT_FOR = 1.days

/** As the settings of the phone count it. */
private const val GIGABYTE = 1_000_000_000L
