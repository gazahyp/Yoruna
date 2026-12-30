package eu.kanade.tachiyomi.ui.reader.loader

import android.content.Context
import eu.kanade.domain.chapter.model.toSChapter
import eu.kanade.tachiyomi.data.cache.ChapterCache
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.reader.PromoMemory
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import mihon.core.archive.archiveReader
import mihon.core.archive.epubReader
import mihon.core.archive.pdfReader
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.model.StubSource
import tachiyomi.i18n.MR
import tachiyomi.source.local.LocalSource
import tachiyomi.source.local.io.Format
import kotlin.time.Duration.Companion.seconds

/**
 * Loader used to retrieve the [PageLoader] for a given chapter.
 *
 * @param checkPicture called with each page that has just loaded, and all pages of its chapter.
 */
class ChapterLoader(
    private val context: Context,
    private val downloadManager: DownloadManager,
    private val downloadProvider: DownloadProvider,
    private val chapterCache: ChapterCache,
    private val appScope: CoroutineScope,
    private val canLoadAhead: () -> Boolean,
    private val dataSaver: DataSaver,
    private val otherSources: OtherSources,
    private val manga: Manga,
    private val source: Source,
    private val checkPicture: suspend (page: ReaderPage, pages: List<ReaderPage>) -> Unit,
) {

    /**
     * Assigns the chapter's page loader and loads the its pages. Returns immediately if the chapter
     * is already loaded.
     */
    suspend fun loadChapter(chapter: ReaderChapter) {
        if (chapterIsReady(chapter)) {
            return
        }

        chapter.state = ReaderChapter.State.Loading
        withContext(Dispatchers.IO) {
            logcat { "Loading pages for ${chapter.chapter.name}" }
            try {
                val pages = getPagesHereOrElsewhere(chapter)

                // If the chapter is partially read, set the starting page to the last the user read
                // otherwise use the requested page.
                if (!chapter.chapter.read) {
                    chapter.requestedPage = chapter.chapter.lastPageRead
                }

                chapter.state = ReaderChapter.State.Loaded(pages)
            } catch (e: Throwable) {
                chapter.state = ReaderChapter.State.Error(e)
                throw e
            }
        }
    }

    private suspend fun getPages(chapter: ReaderChapter): List<ReaderPage> {
        val loader = getPageLoader(chapter)
        chapter.pageLoader = loader

        val pages = loader.getPages()
            .onEach { it.chapter = chapter }

        if (pages.isEmpty()) {
            throw Exception(context.stringResource(MR.strings.page_list_empty_error))
        }
        if (loader.isQuick) checkPictures(pages)
        return pages
    }

    /** Checks the pages that are there already. When that takes long, it goes on while the chapter is open. */
    private suspend fun checkPictures(pages: List<ReaderPage>) {
        val checks = PromoMemory.places(pages.size).map { index ->
            appScope.launch { checkPicture(pages[index], pages) }
        }
        withTimeoutOrNull(PICTURE_CHECK_TIMEOUT) { checks.joinAll() }
    }

    /**
     * Gets the pages of [chapter]. Once the user had to find a chapter of this comic in another source, the next ones
     * come from there by themselves when their own source still doesn't work.
     */
    private suspend fun getPagesHereOrElsewhere(chapter: ReaderChapter): List<ReaderPage> {
        if (chapter.other != null || !otherSources.hasPlace(manga)) return getPages(chapter)

        var error: Throwable? = null
        try {
            withTimeoutOrNull(OWN_SOURCE_TIMEOUT) { getPages(chapter) }?.let { return it }
        } catch (e: Throwable) {
            currentCoroutineContext().ensureActive()
            error = e
        }
        val match = otherSources.findAgain(manga, chapter.chapter)
        if (match == null) {
            // A slow source is still better than nothing
            return if (error == null) getPages(chapter) else throw error
        }
        logcat { "Opening ${chapter.chapter.name} from ${match.source.name}" }
        chapter.openFrom(match)
        chapter.state = ReaderChapter.State.Loading
        return getPages(chapter)
    }

    /**
     * Checks [chapter] to be loaded based on present pages and loader in addition to state.
     */
    private fun chapterIsReady(chapter: ReaderChapter): Boolean {
        return chapter.state is ReaderChapter.State.Loaded && chapter.pageLoader != null
    }

    /**
     * Returns the page loader to use for this [chapter].
     */
    private suspend fun getPageLoader(chapter: ReaderChapter): PageLoader {
        val dbChapter = chapter.chapter
        val other = chapter.other
        val isDownloaded = downloadManager.isChapterDownloadedOnDisk(
            dbChapter.name,
            dbChapter.scanlator,
            dbChapter.url,
            manga.title,
            source,
        )
        return when {
            isDownloaded -> DownloadPageLoader(
                chapter,
                manga,
                source,
                downloadManager,
                downloadProvider,
            )
            source is LocalSource -> source.getFormat(chapter.chapter.toSChapter()).let { format ->
                when (format) {
                    is Format.Directory -> DirectoryPageLoader(format.file)
                    is Format.Archive -> ArchivePageLoader(format.file.archiveReader(context))
                    is Format.Epub -> EpubPageLoader(format.file.epubReader(context))
                    is Format.Pdf -> PdfPageLoader(format.file.pdfReader(context), appScope, context.cacheDir)
                }
            }
            other != null -> getHttpPageLoader(chapter, other.chapter, other.source)
            source is HttpSource -> getHttpPageLoader(chapter, dbChapter, source)
            source is StubSource -> error(context.stringResource(MR.strings.source_not_installed, source.toString()))
            else -> error(context.stringResource(MR.strings.loader_not_implemented_error))
        }
    }

    private fun getHttpPageLoader(chapter: ReaderChapter, requested: Chapter, source: HttpSource) = HttpPageLoader(
        chapter,
        requested,
        source,
        chapterCache,
        appScope,
        canLoadAhead,
        dataSaver,
        checkPicture,
    )
}

/** How long a source may take that didn't work for another chapter, when there is a second one to ask. */
private val OWN_SOURCE_TIMEOUT = 10.seconds

private val PICTURE_CHECK_TIMEOUT = 1.seconds
