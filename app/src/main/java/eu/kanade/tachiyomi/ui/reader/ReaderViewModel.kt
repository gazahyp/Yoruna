package eu.kanade.tachiyomi.ui.reader

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.IntRange
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import dev.icerock.moko.resources.StringResource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactoryKey
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.chapter.model.toSChapter
import eu.kanade.domain.manga.interactor.SetMangaViewerFlags
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.domain.manga.model.readerOrientation
import eu.kanade.domain.manga.model.readingMode
import eu.kanade.domain.source.interactor.GetIncognitoState
import eu.kanade.domain.track.interactor.TrackChapter
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.domain.ui.ReadingGoal
import eu.kanade.tachiyomi.data.cache.ChapterCache
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.download.DownloadCache
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.data.saver.Image
import eu.kanade.tachiyomi.data.saver.ImageSaver
import eu.kanade.tachiyomi.data.saver.Location
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.bookmark.PageBookmark
import eu.kanade.tachiyomi.ui.bookmark.PageBookmarkStore
import eu.kanade.tachiyomi.ui.journal.ComicProgress
import eu.kanade.tachiyomi.ui.journal.PanelGallery
import eu.kanade.tachiyomi.ui.journal.ReadingJournal
import eu.kanade.tachiyomi.ui.journal.StorySoFar
import eu.kanade.tachiyomi.ui.reader.autoscroll.AutoScrollTimer
import eu.kanade.tachiyomi.ui.reader.loader.ChapterLoader
import eu.kanade.tachiyomi.ui.reader.loader.DataSaver
import eu.kanade.tachiyomi.ui.reader.loader.DownloadPageLoader
import eu.kanade.tachiyomi.ui.reader.loader.HttpPageLoader
import eu.kanade.tachiyomi.ui.reader.loader.OtherSources
import eu.kanade.tachiyomi.ui.reader.model.InsertPage
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.model.ViewerChapters
import eu.kanade.tachiyomi.ui.reader.setting.GenreModes
import eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import eu.kanade.tachiyomi.ui.reader.translate.BubbleText
import eu.kanade.tachiyomi.ui.reader.translate.PageOrigin
import eu.kanade.tachiyomi.ui.reader.translate.PageTranslator
import eu.kanade.tachiyomi.ui.reader.translate.TranslatedPage
import eu.kanade.tachiyomi.ui.reader.translate.UnreadableLanguageException
import eu.kanade.tachiyomi.ui.reader.viewer.Viewer
import eu.kanade.tachiyomi.ui.social.PagePanel
import eu.kanade.tachiyomi.util.chapter.filterDownloaded
import eu.kanade.tachiyomi.util.chapter.removeDuplicates
import eu.kanade.tachiyomi.util.editCover
import eu.kanade.tachiyomi.util.lang.byteSize
import eu.kanade.tachiyomi.util.storage.DiskUtil
import eu.kanade.tachiyomi.util.storage.cacheImageDir
import eu.kanade.tachiyomi.util.system.activeNetworkState
import eu.kanade.tachiyomi.util.system.isOnline
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import okio.Buffer
import okio.BufferedSource
import okio.ByteString
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.preference.toggle
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.interactor.UpdateChapter
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.ChapterUpdate
import tachiyomi.domain.chapter.service.getChapterSort
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.history.interactor.GetNextChapters
import tachiyomi.domain.history.interactor.UpsertHistory
import tachiyomi.domain.history.model.HistoryUpdate
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.source.local.image.LocalCoverManager
import tachiyomi.source.local.isLocal
import java.io.IOException
import java.io.InputStream
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Presenter used by the activity to perform background operations.
 */
@AssistedInject
class ReaderViewModel(
    @Assisted private val savedState: SavedStateHandle,
    @AppCoroutineScope private val appScope: CoroutineScope,
    private val context: Context,
    private val sourceManager: SourceManager,
    private val downloadManager: DownloadManager,
    private val downloadProvider: DownloadProvider,
    private val imageSaver: ImageSaver,
    val readerPreferences: ReaderPreferences,
    private val basePreferences: BasePreferences,
    private val downloadPreferences: DownloadPreferences,
    private val trackPreferences: TrackPreferences,
    private val trackChapter: TrackChapter,
    private val getManga: GetManga,
    private val getChaptersByMangaId: GetChaptersByMangaId,
    private val getNextChapters: GetNextChapters,
    private val upsertHistory: UpsertHistory,
    private val updateChapter: UpdateChapter,
    private val setMangaViewerFlags: SetMangaViewerFlags,
    private val getIncognitoState: GetIncognitoState,
    private val libraryPreferences: LibraryPreferences,
    private val coverManager: LocalCoverManager,
    private val updateManga: UpdateManga,
    private val coverCache: CoverCache,
    private val chapterCache: ChapterCache,
    private val downloadCache: DownloadCache,
    val pageBookmarks: PageBookmarkStore,
    private val dataSaver: DataSaver,
    private val readingGoal: ReadingGoal,
    private val readingJournal: ReadingJournal,
    private val storySoFar: StorySoFar,
    private val panelGallery: PanelGallery,
    private val pageTranslator: PageTranslator,
    private val chapterTranslations: ChapterTranslations,
    private val otherSources: OtherSources,
    private val promoPages: PromoPages,
) : ViewModel() {

    @AssistedFactory
    @ViewModelAssistedFactoryKey(ReaderViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): ReaderViewModel {
            return create(extras.createSavedStateHandle())
        }

        fun create(@Assisted savedState: SavedStateHandle): ReaderViewModel
    }

    private val mutableState = MutableStateFlow(State())
    val state = mutableState.asStateFlow()

    /**
     * Ids of the manga and chapter the reader was launched with, taken from the activity intent.
     */
    val mangaId = savedState.get<Long>("manga") ?: -1L
    private val initialChapterId = savedState.get<Long>("chapter") ?: -1L

    val hasValidArgs = mangaId != -1L && initialChapterId != -1L

    private val eventChannel = Channel<Event>()
    val eventFlow = eventChannel.receiveAsFlow()

    /**
     * The manga loaded in the reader. It can be null when instantiated for a short time.
     */
    val manga: Manga?
        get() = state.value.manga

    /**
     * The source of the manga loaded in the reader. Null until it has been resolved.
     */
    val source: Source?
        get() = state.value.source

    /**
     * The chapter id of the currently loaded chapter. Used to restore from process kill.
     */
    private var chapterId = savedState.get<Long>("chapter_id") ?: -1L
        set(value) {
            savedState["chapter_id"] = value
            field = value
        }

    /**
     * The visible page index of the currently loaded chapter. Used to restore from process kill.
     */
    private var chapterPageIndex = savedState.get<Int>("page_index") ?: -1
        set(value) {
            savedState["page_index"] = value
            field = value
        }

    /**
     * The chapter loader for the loaded manga. It'll be null until [manga] is set.
     */
    private var loader: ChapterLoader? = null

    private var nextTranslationWarning = 0L

    /** The pages to translate before they are shown, with the settings for that. */
    private val pagesAhead = MutableStateFlow("" to emptyList<ReaderPage>())

    /**
     * The time the chapter was started reading
     */
    private var chapterReadStartTime: Instant? = null

    // Serializes the progress writes, which outlive the reader, so they are applied in order
    private val progressWrites = Mutex()

    // Set on Main, flushed from the chapter load too
    @Volatile
    private var pendingProgressChapter: ReaderChapter? = null
    private var pendingProgressSave: Job? = null

    private var chapterToDownload: Download? = null

    /** The pages that were looked at last, to tell the story after a long break. */
    private val lastPages = ArrayDeque<ReaderPage>()

    private var unfilteredChapterList: List<Chapter>? = null

    private suspend fun getUnfilteredChapterList(): List<Chapter> {
        return unfilteredChapterList
            ?: getChaptersByMangaId.await(manga!!.id, applyScanlatorFilter = false)
                .also { unfilteredChapterList = it }
    }

    /**
     * Chapter list for the active manga. Loaded by [init].
     */
    private lateinit var chapterList: List<ReaderChapter>

    private var chapterPositions = emptyMap<Long, Int>()
    private var chapterCount = 0

    /** Such as "12/80", where chapters that are skipped count too. */
    fun positionOf(chapter: ReaderChapter): String? = chapterPositions[chapter.chapter.id]?.let { "$it/$chapterCount" }

    /** Going back and forth on the last page does not finish a chapter again. */
    private val finishedChapters = HashSet<Long>()

    private suspend fun loadChapterList(): List<ReaderChapter> {
        val manga = manga!!
        val chapters = getChaptersByMangaId.await(manga.id, applyScanlatorFilter = true)
            .let { filtered ->
                if (filtered.any { it.id == chapterId }) {
                    filtered
                } else {
                    filtered + getUnfilteredChapterList().filter { it.id == chapterId }
                }
            }

        chapterPositions = ComicProgress.positions(chapters)
        chapterCount = ComicProgress.of(chapters).total

        val selectedChapter = chapters.find { it.id == chapterId }
            ?: error("Requested chapter of id $chapterId not found in chapter list")

        // Someone who opens a chapter they have read reads the comic again, and needs the other read ones too
        val isRereading = selectedChapter.read
        val skipsRead = readerPreferences.skipRead.get() && !isRereading

        val chaptersForReader = when {
            (skipsRead || readerPreferences.skipFiltered.get()) -> {
                val filteredChapters = chapters.filterNot {
                    when {
                        skipsRead && it.read -> true
                        readerPreferences.skipFiltered.get() -> {
                            (manga.unreadFilterRaw == Manga.CHAPTER_SHOW_READ && !it.read) ||
                                (manga.unreadFilterRaw == Manga.CHAPTER_SHOW_UNREAD && it.read && !isRereading) ||
                                (
                                    manga.downloadedFilterRaw == Manga.CHAPTER_SHOW_DOWNLOADED &&
                                        !downloadManager.isChapterDownloaded(
                                            it.name,
                                            it.scanlator,
                                            it.url,
                                            manga.title,
                                            manga.source,
                                        )
                                    ) ||
                                (
                                    manga.downloadedFilterRaw == Manga.CHAPTER_SHOW_NOT_DOWNLOADED &&
                                        downloadManager.isChapterDownloaded(
                                            it.name,
                                            it.scanlator,
                                            it.url,
                                            manga.title,
                                            manga.source,
                                        )
                                    ) ||
                                (manga.bookmarkedFilterRaw == Manga.CHAPTER_SHOW_BOOKMARKED && !it.bookmark) ||
                                (manga.bookmarkedFilterRaw == Manga.CHAPTER_SHOW_NOT_BOOKMARKED && it.bookmark)
                        }
                        else -> false
                    }
                }

                if (filteredChapters.any { it.id == chapterId }) {
                    filteredChapters
                } else {
                    filteredChapters + listOf(selectedChapter)
                }
            }
            else -> chapters
        }

        return chaptersForReader
            .sortedWith(getChapterSort(manga, sortDescending = false))
            .run {
                if (readerPreferences.skipDupe.get()) {
                    removeDuplicates(selectedChapter)
                } else {
                    this
                }
            }
            .run {
                if (basePreferences.downloadedOnly.get()) {
                    filterDownloaded(manga, downloadCache)
                } else {
                    this
                }
            }
            .map(::ReaderChapter)
    }

    private var incognitoMode: Boolean = false
    private val downloadAheadAmount = downloadPreferences.autoDownloadWhileReading.get()

    init {
        viewModelScope.launch(Dispatchers.Default) { translateAhead() }

        // To save state
        state.map { it.viewerChapters?.currChapter }
            .distinctUntilChanged()
            .filterNotNull()
            .onEach { currentChapter ->
                if (chapterPageIndex >= 0) {
                    // Restore from SavedState
                    currentChapter.requestedPage = chapterPageIndex
                } else if (!currentChapter.chapter.read) {
                    currentChapter.requestedPage = currentChapter.chapter.lastPageRead
                }
                chapterId = currentChapter.chapter.id
            }
            .launchIn(viewModelScope)

        combine(
            state.map { it.viewerChapters?.currChapter?.chapter?.id }.distinctUntilChanged(),
            chapterTranslations.running,
        ) { chapterId, running -> running[chapterId] }
            .onEach { progress -> mutableState.update { it.copy(chapterTranslation = progress) } }
            .launchIn(viewModelScope)

        readerPreferences.skipPromoPages.changes()
            .drop(1)
            .onEach { isSkipped -> if (isSkipped) checkOpenChapters() else showPages { true } }
            .launchIn(viewModelScope)

        if (hasValidArgs) {
            viewModelScope.launch { init() }
        }
    }

    override fun onCleared() {
        val currentChapters = state.value.viewerChapters
        if (currentChapters != null) {
            currentChapters.unref()
            chapterToDownload?.let {
                // viewModelScope is already cancelled here
                appScope.launch { downloadManager.addDownloadsToStartOfQueue(listOf(it)) }
            }
        }
    }

    /**
     * Called when the user pressed the back button and is going to leave the reader. Used to
     * trigger deletion of the downloaded chapters.
     */
    fun onActivityFinish() {
        deletePendingChapters()
    }

    /**
     * Initializes this presenter with the [mangaId] and [initialChapterId] the reader was launched
     * with. This method will fetch the manga from the database and initialize the initial chapter.
     * Failures are reported through [State.initError].
     */
    private suspend fun init() {
        withContext(Dispatchers.IO) {
            try {
                val manga = getManga.await(mangaId) ?: error("Requested manga of id $mangaId not found")
                val source = sourceManager.getOrStub(manga.source)
                incognitoMode = getIncognitoState.await(manga.source)
                mutableState.update { it.copy(manga = manga, source = source) }
                if (chapterId == -1L) chapterId = initialChapterId

                storySoFar.load(manga)?.takeIf { storySoFar.takeTurn(manga) }?.let { story ->
                    mutableState.update { it.copy(dialog = Dialog.Story(story)) }
                }

                loader = ChapterLoader(
                    context,
                    downloadManager,
                    downloadProvider,
                    chapterCache,
                    appScope,
                    ::canLoadAhead,
                    dataSaver,
                    otherSources,
                    manga,
                    source,
                    ::checkPicture,
                )

                chapterList = loadChapterList()
                val firstChapter = chapterList.first { chapterId == it.chapter.id }
                try {
                    loadChapter(loader!!, firstChapter)
                } catch (e: Throwable) {
                    onChapterFailed(firstChapter, e)
                }
            } catch (e: Throwable) {
                if (e is CancellationException) {
                    throw e
                }
                mutableState.update { it.copy(initError = e) }
            }
        }
    }

    /**
     * Loads the given [chapter] with this [loader] and updates the currently active chapters.
     * Callers must handle errors.
     */
    private suspend fun loadChapter(
        loader: ChapterLoader,
        chapter: ReaderChapter,
    ): ViewerChapters {
        loader.loadChapter(chapter)

        val chapterPos = chapterList.indexOf(chapter)
        val newChapters = ViewerChapters(
            chapter,
            chapterList.getOrNull(chapterPos - 1),
            chapterList.getOrNull(chapterPos + 1),
        )
        preloadNextChapterAfter(newChapters)

        withContext(Dispatchers.Main) {
            val toDownload = cancelQueuedDownloads(newChapters.currChapter)
            mutableState.update {
                // Add new references first to avoid unnecessary recycling
                newChapters.ref()
                it.viewerChapters?.unref()

                chapterToDownload = toDownload
                it.copy(
                    viewerChapters = newChapters,
                    bookmarked = newChapters.currChapter.chapter.bookmark,
                    hiddenPages = newChapters.currChapter.hiddenPages,
                )
            }
        }
        return newChapters
    }

    /**
     * Called when the user changed to the given [chapter] when changing pages from the viewer.
     * It's used only to set this chapter as active.
     */
    private fun loadNewChapter(chapter: ReaderChapter) {
        val loader = loader ?: return

        viewModelScope.launch(Dispatchers.IO) {
            logcat { "Loading ${chapter.chapter.url}" }

            updateHistory()
            restartReadTimer()

            try {
                loadChapter(loader, chapter)
            } catch (e: Throwable) {
                if (e is CancellationException) {
                    throw e
                }
                logcat(LogPriority.ERROR, e)
            }
        }
    }

    /**
     * Called when the user is going to load the prev/next chapter through the toolbar buttons. Returns whether that
     * worked. When it didn't, the open chapter stays, and the user can choose what to do.
     */
    private suspend fun openChapter(chapter: ReaderChapter): Boolean {
        val loader = loader ?: return false

        logcat { "Opening ${chapter.chapter.url}" }

        mutableState.update { it.copy(isLoadingAdjacentChapter = true) }
        return try {
            withContext(Dispatchers.IO) {
                loadChapter(loader, chapter)
            }
            true
        } catch (e: Throwable) {
            onChapterFailed(chapter, e)
            false
        } finally {
            mutableState.update { it.copy(isLoadingAdjacentChapter = false) }
        }
    }

    /** Lets the user choose what to do about [chapter], which didn't open because of [error]. */
    private suspend fun onChapterFailed(chapter: ReaderChapter, error: Throwable) {
        currentCoroutineContext().ensureActive()
        logcat(LogPriority.ERROR, error)
        mutableState.update { it.copy(dialog = Dialog.ChapterError(chapter, error)) }
    }

    /** Tries to open [chapter] again after it failed. */
    fun retryChapter(chapter: ReaderChapter) {
        closeDialog()
        viewModelScope.launch { reopen(chapter) }
    }

    private suspend fun reopen(chapter: ReaderChapter) {
        // The one that the reader was started with opens where the user left it
        val isFirst = getCurrentChapter() == null
        if (openChapter(chapter) && !isFirst) eventChannel.send(Event.ChapterOpened)
    }

    /** Whether [chapter] comes from the internet, so that another source can have it too. */
    fun canFindElsewhere(chapter: ReaderChapter): Boolean =
        source?.isLocal() == false && chapter.pageLoader?.isLocal != true

    private var elsewhereSearch: Job? = null

    /**
     * Looks for [chapter] in the other installed sources, for when its own source can't open it. A second search goes
     * past the source that was found before.
     *
     * @param openNow whether to go to the chapter then, instead of only having it ready where it belongs.
     */
    fun findElsewhere(chapter: ReaderChapter, openNow: Boolean = false) {
        val manga = manga ?: return
        val source = source ?: return
        if (!context.isOnline()) {
            context.toast(MR.strings.download_notifier_no_network)
            return
        }
        val failed = state.value.dialog as? Dialog.ChapterError
        elsewhereSearch?.cancel()
        elsewhereSearch = viewModelScope.launch {
            val tried = chapter.tried.toSet()
            val candidates = withContext(Dispatchers.IO) { otherSources.candidates(source, tried) }
            if (candidates.isEmpty() && tried.isEmpty()) {
                context.toast(MR.strings.no_other_sources, Toast.LENGTH_LONG)
                return@launch
            }
            mutableState.update {
                it.copy(dialog = Dialog.FindingElsewhere(candidates.sumOf { sources -> sources.size }, failed))
            }
            val match = withContext(Dispatchers.IO) {
                otherSources.findAgain(manga, chapter.chapter, tried)
                    ?: otherSources.find(candidates, manga, chapter.chapter)
            }
            if (match == null) {
                // The next search starts all over
                chapter.tried.clear()
                context.toast(MR.strings.not_found_elsewhere, Toast.LENGTH_LONG)
                mutableState.update { it.copy(dialog = failed) }
                return@launch
            }
            mutableState.update { it.copy(dialog = null) }
            context.toast(
                context.stringResource(MR.strings.found_elsewhere, match.source.toString(), match.chapter.name),
                Toast.LENGTH_LONG,
            )
            val pageIndex = state.value.currentPage - 1
            chapter.openFrom(match)
            when {
                openNow -> reopen(chapter)
                chapter == getCurrentChapter() -> replacePages(chapter, pageIndex)
                else -> withContext(Dispatchers.IO) { preload(chapter) }
            }
        }
    }

    fun cancelElsewhereSearch() {
        elsewhereSearch?.cancel()
        mutableState.update { state ->
            val search = state.dialog as? Dialog.FindingElsewhere
            if (search == null) state else state.copy(dialog = search.failed)
        }
    }

    /** Loads the pages of the open [chapter] again, as they come from somewhere else now, and stays at [pageIndex]. */
    private suspend fun replacePages(chapter: ReaderChapter, pageIndex: Int) {
        val loader = loader ?: return
        try {
            withContext(Dispatchers.IO) { loader.loadChapter(chapter) }
        } catch (e: Throwable) {
            return onChapterFailed(chapter, e)
        }
        chapter.requestedPage = pageIndex
        mutableState.update { it.copy(hiddenPages = chapter.hiddenPages) }
        eventChannel.send(Event.ReloadViewerChapters)
    }

    private var pageOnScreen: ReaderPage? = null

    /** The pictures that aren't part of the comic. */
    private var promos = emptySet<String>()

    /**
     * Finds out whether [page], which has just loaded, is one to leave out.
     *
     * @param pages all pages of its chapter, which may not be open yet.
     */
    private suspend fun checkPicture(page: ReaderPage, pages: List<ReaderPage>) {
        val manga = manga ?: return
        if (!readerPreferences.skipPromoPages.get()) return
        val source = page.chapter.other?.source?.id ?: manga.source
        val promos = promoPages.check(manga.id, source, page, pages.size, isRemembered = !incognitoMode)
        if (promos.isEmpty()) return
        withContext(Dispatchers.Main) {
            this@ReaderViewModel.promos = promos
            hidePromoPages(pages)
        }
    }

    private fun checkOpenChapters() {
        openChapters().forEach { chapter ->
            val pages = chapter.pages ?: return@forEach
            if (!chapter.canCheckPictures()) return@forEach
            PromoMemory.places(pages.size).map { pages[it] }.filter { it.status == Page.State.Ready }.forEach { page ->
                viewModelScope.launch { checkPicture(page, pages) }
            }
        }
    }

    /** Whether that doesn't mean to unpack the whole file again for each page. */
    private fun ReaderChapter.canCheckPictures() = pageLoader?.run { isQuick || !isLocal } == true

    private fun openChapters() =
        state.value.viewerChapters?.run { listOfNotNull(prevChapter, currChapter, nextChapter) }.orEmpty()

    /**
     * Leaves out the [promos] in the open chapters and in the [loading] pages. What the user sees at the moment stays
     * until they went on.
     */
    private fun hidePromoPages(loading: List<ReaderPage> = emptyList()) {
        if (promos.isEmpty()) return
        val chapters = openChapters()
        val found = (chapters.flatMap { it.pages.orEmpty() } + loading).filter { !it.isHidden && it.picture in promos }
        if (found.isEmpty()) return

        val shown = chapters.flatMap { it.shownPages.orEmpty() }
        val position = shown.indexOf(pageOnScreen)
        val reach = if (state.value.viewer?.isStrip == true) 3 else 1
        val visible = if (position == -1) {
            emptySet()
        } else {
            shown.subList(maxOf(position - reach, 0), minOf(position + reach + 1, shown.size))
                // Without the last page, the user would be sent back to the one before it
                .filter { it.status == Page.State.Ready || (it == pageOnScreen && it.isLastShown()) }
                .toSet()
        }
        hide(found - visible)
    }

    private fun hide(pages: List<ReaderPage>) {
        if (pages.isEmpty()) return
        pages.forEach { it.isHidden = true }
        onShownPagesChanged()
        // What is left of the chapter may be all read already
        val page = pageOnScreen ?: return
        val chapter = page.chapter
        if (chapter == getCurrentChapter() && !chapter.chapter.read && page.isLastShown()) {
            updateChapterProgress(chapter, page)
        }
    }

    private fun showPages(isShown: (ReaderPage) -> Boolean) {
        val pages = openChapters().flatMap { it.pages.orEmpty() }.filter { it.isHidden && isShown(it) }
        if (pages.isEmpty()) return
        pages.forEach { it.isHidden = false }
        onShownPagesChanged()
    }

    private fun onShownPagesChanged() {
        mutableState.update { it.copy(hiddenPages = it.currentChapter?.hiddenPages ?: 0) }
        viewModelScope.launch { eventChannel.send(Event.ReloadViewerChapters) }
    }

    private fun ReaderPage.isLastShown() = this == chapter.shownPages?.lastOrNull()

    /** Whether the user can choose to leave out the picture of [page] in all chapters. */
    fun canHidePicture(page: ReaderPage): Boolean = readerPreferences.skipPromoPages.get() &&
        page.status == Page.State.Ready &&
        page.chapter.canCheckPictures() &&
        page.index in PromoMemory.ends(page.chapter.pages.orEmpty().size)

    /** Leaves out the picture of [page] in all chapters. */
    fun hidePicture(page: ReaderPage) {
        val whole = if (page is InsertPage) page.parent else page
        viewModelScope.launch {
            promos = promoPages.hide(whole) ?: return@launch
            hide(openChapters().flatMap { it.pages.orEmpty() }.filter { !it.isHidden && it.picture == whole.picture })
            context.toast(MR.strings.promo_page_hidden)
        }
    }

    /** Shows the pages of the open chapter that were left out, here and in all other chapters. */
    fun showHiddenPages() {
        val pictures = getCurrentChapter()?.pages.orEmpty().filter { it.isHidden }.mapNotNull { it.picture }.toSet()
        viewModelScope.launch {
            promos = promoPages.keep(pictures)
            showPages { it.picture in pictures }
        }
    }

    private var nextChapterPreloadJob: Job? = null

    /**
     * Preloads the next chapter of [chapters] once the current one has loaded, so it doesn't take bandwidth from the
     * pages being read. Skipped when loading ahead isn't allowed on this network.
     */
    private fun preloadNextChapterAfter(chapters: ViewerChapters) {
        val nextChapter = chapters.nextChapter ?: return
        nextChapterPreloadJob?.cancel()
        nextChapterPreloadJob = viewModelScope.launch(Dispatchers.IO) {
            if (!canLoadAhead()) return@launch
            val current = chapters.currChapter
            // Only online pages load in the background; other loaders load a page once it's shown
            if (current.pageLoader is HttpPageLoader) {
                current.pages.orEmpty().forEach { page ->
                    page.statusFlow.first { it == Page.State.Ready || it is Page.State.Error }
                }
            }
            preload(nextChapter)
        }
    }

    /**
     * Whether online chapters may load past the pages near the one being read.
     */
    private fun canLoadAhead(): Boolean =
        !readerPreferences.loadAheadOnlyOverWifi.get() || context.activeNetworkState().isWifi

    /**
     * Called when the viewers decide it's a good time to preload a [chapter] and improve the UX so
     * that the user doesn't have to wait too long to continue reading.
     */
    suspend fun preload(chapter: ReaderChapter) {
        if (chapter.state is ReaderChapter.State.Loaded || chapter.state == ReaderChapter.State.Loading) {
            return
        }

        if (chapter.pageLoader?.isLocal == false) {
            val manga = manga ?: return
            val dbChapter = chapter.chapter
            val source = state.value.source ?: return
            val isDownloaded = downloadManager.isChapterDownloadedOnDisk(
                dbChapter.name,
                dbChapter.scanlator,
                dbChapter.url,
                manga.title,
                source,
            )
            if (isDownloaded) {
                chapter.state = ReaderChapter.State.Wait
            }
        }

        if (chapter.state != ReaderChapter.State.Wait && chapter.state !is ReaderChapter.State.Error) {
            return
        }

        val loader = loader ?: return
        try {
            logcat { "Preloading ${chapter.chapter.url}" }
            loader.loadChapter(chapter)
        } catch (e: Throwable) {
            if (e is CancellationException) {
                throw e
            }
            return
        }
        eventChannel.trySend(Event.ReloadViewerChapters)
    }

    fun onViewerLoaded(viewer: Viewer?) {
        mutableState.update {
            it.copy(viewer = viewer)
        }
    }

    /**
     * Called every time a page changes on the reader. Used to mark the flag of chapters being
     * read, update tracking services, enqueue downloaded chapter deletion, and updating the active chapter if this
     * [page]'s chapter is different from the currently active.
     */
    fun onPageSelected(page: ReaderPage) {
        // InsertPage doesn't change page progress
        if (page is InsertPage) {
            return
        }

        val selectedChapter = page.chapter
        val pages = selectedChapter.pages ?: return
        pageOnScreen = page

        if (lastPages.lastOrNull() !== page) {
            lastPages.remove(page)
            lastPages.addLast(page)
            if (lastPages.size > StorySoFar.PAGES) lastPages.removeFirst()
        }

        // Save last page read and mark as read if needed
        updateChapterProgress(selectedChapter, page)

        if (selectedChapter != getCurrentChapter()) {
            logcat { "Setting ${selectedChapter.chapter.url} as active" }
            loadNewChapter(selectedChapter)
        }

        val inDownloadRange = page.number.toDouble() / pages.size > 0.25
        if (inDownloadRange) {
            downloadNextChapters()
        }

        eventChannel.trySend(Event.PageChanged)
        planTranslations(page)
        hidePromoPages()
    }

    private fun downloadNextChapters() {
        if (downloadAheadAmount == 0) return
        val manga = manga ?: return

        // Only download ahead if current + next chapter is already downloaded too to avoid jank
        if (getCurrentChapter()?.pageLoader !is DownloadPageLoader) return
        val nextChapter = state.value.viewerChapters?.nextChapter?.chapter ?: return

        viewModelScope.launch(Dispatchers.IO) {
            val isNextChapterDownloaded = downloadManager.isChapterDownloaded(
                nextChapter.name,
                nextChapter.scanlator,
                nextChapter.url,
                manga.title,
                manga.source,
            )
            if (!isNextChapterDownloaded) return@launch

            val chaptersToDownload = getNextChapters.await(manga.id, nextChapter.id).run {
                if (readerPreferences.skipDupe.get()) {
                    removeDuplicates(nextChapter)
                } else {
                    this
                }
            }.take(downloadAheadAmount)

            downloadManager.downloadChapters(
                manga,
                chaptersToDownload,
            )
        }
    }

    /**
     * Removes [currentChapter] from download queue
     * if setting is enabled and [currentChapter] is queued for download
     */
    private suspend fun cancelQueuedDownloads(currentChapter: ReaderChapter): Download? {
        return downloadManager.getQueuedDownloadOrNull(currentChapter.chapter.id)?.also {
            downloadManager.cancelQueuedDownloads(listOf(it))
        }
    }

    /**
     * Determines if deleting option is enabled and nth to last chapter actually exists.
     * If both conditions are satisfied enqueues chapter for delete
     * @param currentChapter current chapter, which is going to be marked as read.
     */
    private suspend fun deleteChapterIfNeeded(currentChapter: ReaderChapter) {
        val removeAfterReadSlots = downloadPreferences.removeAfterReadSlots.get()
        if (removeAfterReadSlots == -1) return

        // Determine which chapter should be deleted and enqueue
        val currentChapterPosition = chapterList.indexOf(currentChapter)
        val chapterToDelete = chapterList.getOrNull(currentChapterPosition - removeAfterReadSlots)

        // If chapter is completely read, no need to download it
        chapterToDownload = null

        if (chapterToDelete == null || !chapterToDelete.chapter.read) return

        val markDuplicateAsRead = libraryPreferences.markDuplicateReadChapterAsRead.get()
            .contains(LibraryPreferences.MARK_DUPLICATE_CHAPTER_READ_EXISTING)
        val duplicateChapters = if (markDuplicateAsRead) {
            getUnfilteredChapterList()
                .filter {
                    it.id != chapterToDelete.chapter.id &&
                        it.isRecognizedNumber &&
                        it.chapterNumber == chapterToDelete.chapter.chapterNumber
                }
                // The list is loaded once, before these were marked read along with chapterToDelete
                .map { it.copy(read = true) }
        } else {
            emptyList()
        }
        enqueueDeleteChapters(listOf(chapterToDelete.chapter) + duplicateChapters)
    }

    /**
     * Saves the chapter progress (last read page and whether it's read)
     * if incognito mode isn't on.
     *
     * Completing a chapter is saved right away. Other page changes are saved once the reader settles on a page, or
     * when [saveChapterProgress] is called, so flipping through pages doesn't write to the database on every page.
     */
    private fun updateChapterProgress(readerChapter: ReaderChapter, page: Page) {
        val pageIndex = page.index

        mutableState.update {
            it.copy(currentPage = pageIndex + 1)
        }
        readerChapter.requestedPage = pageIndex
        chapterPageIndex = pageIndex

        if (incognitoMode || page.status is Page.State.Error) return

        val isComplete = readerChapter.shownPages?.lastOrNull()?.index == pageIndex
        val read = readerChapter.chapter.read || isComplete
        // A page change in another chapter would replace that chapter's pending save
        if (pendingProgressChapter != readerChapter) saveChapterProgress()
        readerChapter.update { it.copy(lastPageRead = pageIndex, read = read) }
        pendingProgressSave?.cancel()

        if (isComplete) {
            pendingProgressChapter = null
            writeChapterProgress(readerChapter, onComplete = true)
        } else {
            pendingProgressChapter = readerChapter
            pendingProgressSave = viewModelScope.launch {
                delay(PROGRESS_SAVE_DELAY)
                saveChapterProgress()
            }
        }
    }

    /**
     * Writes the progress of the chapter whose page change hasn't been saved yet.
     */
    private fun saveChapterProgress() {
        val readerChapter = pendingProgressChapter ?: return
        pendingProgressChapter = null
        writeChapterProgress(readerChapter, onComplete = false)
    }

    /**
     * Writes the progress of [readerChapter] on the app scope, so it's saved even when the reader is closing.
     */
    private fun writeChapterProgress(readerChapter: ReaderChapter, onComplete: Boolean) {
        // Immediate and through the mutex, which is fair, so the writes land in the order they were made
        appScope.launch(Dispatchers.Main.immediate) {
            progressWrites.withLock {
                if (onComplete) updateChapterProgressOnComplete(readerChapter)

                val chapter = readerChapter.chapter
                updateChapter.await(
                    ChapterUpdate(chapter.id) {
                        read = chapter.read
                        lastPageRead = chapter.lastPageRead
                    },
                )
            }
        }
    }

    private suspend fun updateChapterProgressOnComplete(readerChapter: ReaderChapter) {
        if (finishedChapters.add(readerChapter.chapter.id)) manga?.let { readingJournal.add(it, chapters = 1) }
        updateTrackChapterRead(readerChapter)
        deleteChapterIfNeeded(readerChapter)

        val markDuplicateAsRead = libraryPreferences.markDuplicateReadChapterAsRead.get()
            .contains(LibraryPreferences.MARK_DUPLICATE_CHAPTER_READ_EXISTING)
        if (!markDuplicateAsRead) return

        val duplicateUnreadChapters = getUnfilteredChapterList()
            .mapNotNull { chapter ->
                if (
                    !chapter.read &&
                    chapter.isRecognizedNumber &&
                    chapter.chapterNumber == readerChapter.chapter.chapterNumber
                ) {
                    ChapterUpdate(chapter.id) { read = true }
                } else {
                    null
                }
            }
        updateChapter.awaitAll(duplicateUnreadChapters)
    }

    fun restartReadTimer() {
        chapterReadStartTime = Clock.System.now()
    }

    /**
     * Saves the chapter last read history on the app scope, so it's written even when the reader is closing.
     */
    fun saveHistory() {
        // Immediate so the read time is taken when the reader pauses
        appScope.launch(Dispatchers.Main.immediate) { updateHistory() }
    }

    /**
     * Saves the chapter last read history if incognito mode isn't on.
     */
    private suspend fun updateHistory() {
        saveChapterProgress()
        getCurrentChapter()?.let { readerChapter ->
            if (incognitoMode) return@let

            val chapterId = readerChapter.chapter.id
            val endTime = Clock.System.now()
            val sessionReadDuration = chapterReadStartTime?.let { (endTime - it).inWholeMilliseconds } ?: 0
            chapterReadStartTime = null

            upsertHistory.await(HistoryUpdate(chapterId, endTime, sessionReadDuration))
            if (readingGoal.add(sessionReadDuration)) context.toast(MR.strings.reading_goal_reached)
            manga?.let { readingJournal.add(it, millis = sessionReadDuration) }
        }
    }

    /** Keeps the last pages for [StorySoFar], unless the reading is private. */
    fun saveStory() {
        val manga = manga ?: return
        if (incognitoMode) return
        val pages = lastPages.filter { it.status == Page.State.Ready && !it.isHidden }
        val chapterName = pages.lastOrNull()?.chapter?.chapter?.name ?: return
        val streams = pages.mapNotNull { it.stream }
        appScope.launch(Dispatchers.IO) { storySoFar.save(manga, chapterName, streams) }
    }

    /**
     * Called from the activity to load and set the next chapter as active. Returns whether that worked.
     */
    suspend fun loadNextChapter(): Boolean {
        val nextChapter = state.value.viewerChapters?.nextChapter ?: return false
        return openChapter(nextChapter)
    }

    /**
     * Called from the activity to load and set the previous chapter as active. Returns whether that worked.
     */
    suspend fun loadPreviousChapter(): Boolean {
        val prevChapter = state.value.viewerChapters?.prevChapter ?: return false
        return openChapter(prevChapter)
    }

    /**
     * Returns the currently active chapter.
     */
    private fun getCurrentChapter(): ReaderChapter? {
        return state.value.currentChapter
    }

    fun getSource() = state.value.source as? HttpSource

    /** Where the pages of the open chapter come from. */
    fun getChapterSource() = getCurrentChapter()?.other?.source ?: getSource()

    fun getChapterUrl(): String? {
        val readerChapter = getCurrentChapter() ?: return null
        val chapter = readerChapter.other?.chapter ?: readerChapter.chapter
        val source = getChapterSource() ?: return null

        return try {
            source.getChapterUrl(chapter.toSChapter())
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            null
        }
    }

    /**
     * Bookmarks the currently active chapter.
     */
    fun toggleChapterBookmark() {
        val readerChapter = getCurrentChapter() ?: return
        val bookmarked = !readerChapter.chapter.bookmark
        readerChapter.update { it.copy(bookmark = bookmarked) }

        // On Main so quick toggles are saved in order
        viewModelScope.launch {
            updateChapter.await(
                ChapterUpdate(readerChapter.chapter.id) {
                    bookmark = bookmarked
                },
            )
        }

        mutableState.update {
            it.copy(
                bookmarked = bookmarked,
            )
        }
    }

    /**
     * The bookmark that [page] of the current title has or would get.
     */
    fun bookmarkOf(page: ReaderPage): PageBookmark? {
        val manga = manga ?: return null
        val chapter = page.chapter.chapter
        return PageBookmark(
            source = manga.source,
            mangaUrl = manga.url,
            chapterUrl = chapter.url,
            page = page.index,
            title = manga.title,
            chapterName = chapter.name,
            addedAt = Clock.System.now().toEpochMilliseconds(),
        )
    }

    /**
     * Bookmarks [page], or removes its bookmark. Returns whether it's bookmarked now, null when it can't be.
     */
    fun togglePageBookmark(page: ReaderPage? = getCurrentPage()): Boolean? {
        val bookmark = page?.let(::bookmarkOf) ?: return null
        val added = pageBookmarks.toggle(bookmark)
        val stream = page.stream
        if (added && stream != null && page.status == Page.State.Ready) {
            appScope.launch(Dispatchers.IO) { pageBookmarks.savePreview(bookmark, stream) }
        }
        return added
    }

    fun getCurrentPage(): ReaderPage? {
        val state = state.value
        return state.currentChapter?.pages?.getOrNull(state.currentPage - 1)
    }

    fun setAutoScroll(enabled: Boolean) {
        // A timer belongs to one session of automatic reading
        mutableState.update { it.copy(autoScroll = enabled, autoScrollTimer = null) }
    }

    /** @param minutes null to stop after the current chapter. */
    fun startAutoScrollTimer(minutes: Int?) {
        val timer = if (minutes != null) {
            AutoScrollTimer.After(minutes, SystemClock.elapsedRealtime() + minutes * 60_000L)
        } else {
            val id = state.value.currentChapter?.chapter?.id ?: return
            val later = chapterList.dropWhile { it.chapter.id != id }.drop(1).mapTo(HashSet()) { it.chapter.id }
            AutoScrollTimer.EndOfChapter(id, later)
        }
        mutableState.update { it.copy(autoScrollTimer = timer) }
    }

    fun cancelAutoScrollTimer() {
        mutableState.update { it.copy(autoScrollTimer = null) }
    }

    /** Returns the reading mode of this comic, or the one for its genre, or the default one. */
    fun getMangaReadingMode(): Int {
        val own = manga?.readingMode?.toInt()
        if (own != null && ReadingMode.fromPreference(own) != ReadingMode.DEFAULT) return own
        return GenreModes.modeFor(
            modes = readerPreferences.genreModes.get(),
            genre = getReadingModeGenre(),
            default = readerPreferences.defaultReadingMode.get(),
        )
    }

    /** Returns the genre that decides how this comic is read as long as it has no reading mode of its own. */
    fun getReadingModeGenre(): String? =
        GenreModes.find(readerPreferences.genreModes.get(), manga?.genre, getSource()?.name)

    private var readingModeJob: Job? = null

    /**
     * Updates the viewer position for the open manga.
     */
    fun setMangaReadingMode(readingMode: ReadingMode) {
        val manga = manga ?: return
        // Only the latest pick matters, and letting an older one finish last would restore its choice
        readingModeJob?.cancel()
        readingModeJob = viewModelScope.launch(Dispatchers.IO) {
            setMangaViewerFlags.awaitSetReadingMode(manga.id, readingMode.flagValue.toLong())
            val updatedManga = getManga.await(manga.id)
            val currChapters = state.value.viewerChapters
            if (currChapters != null) {
                // Save current page
                val currChapter = currChapters.currChapter
                currChapter.requestedPage = currChapter.chapter.lastPageRead

                mutableState.update { it.copy(manga = updatedManga) }
                eventChannel.send(Event.ReloadViewerChapters)
            }
        }
    }

    /**
     * Returns the orientation type used by this manga or the default one.
     */
    fun getMangaOrientation(resolveDefault: Boolean = true): Int {
        val default = readerPreferences.defaultOrientationType.get()
        val orientation = ReaderOrientation.fromPreference(manga?.readerOrientation?.toInt())
        return when {
            resolveDefault && orientation == ReaderOrientation.DEFAULT -> default
            else -> manga?.readerOrientation?.toInt() ?: default
        }
    }

    private var orientationJob: Job? = null

    /**
     * Updates the orientation type for the open manga.
     */
    fun setMangaOrientationType(orientation: ReaderOrientation) {
        val manga = manga ?: return
        // Only the latest pick matters, and letting an older one finish last would restore its choice
        orientationJob?.cancel()
        orientationJob = viewModelScope.launch(Dispatchers.IO) {
            setMangaViewerFlags.awaitSetOrientation(manga.id, orientation.flagValue.toLong())
            val updatedManga = getManga.await(manga.id)
            val currChapters = state.value.viewerChapters
            if (currChapters != null) {
                // Save current page
                val currChapter = currChapters.currChapter
                currChapter.requestedPage = currChapter.chapter.lastPageRead

                mutableState.update { it.copy(manga = updatedManga) }
                eventChannel.send(Event.SetOrientation(getMangaOrientation()))
                eventChannel.send(Event.ReloadViewerChapters)
            }
        }
    }

    fun toggleTranslation(): Boolean {
        nextTranslationWarning = 0
        return readerPreferences.translatePages.toggle().also { planTranslations(getCurrentPage()) }
    }

    private fun planTranslations(page: ReaderPage?) {
        val amount = readerPreferences.translateAhead.get()
        val pages = page?.chapter?.shownPages
        pagesAhead.value = if (pages != null && amount > 0 && readerPreferences.translatePages.get()) {
            pageTranslator.settings() to pages.filter { it.index > page.index }.take(amount)
        } else {
            "" to emptyList()
        }
    }

    /** Translates the pages in [pagesAhead] one after the other, as soon as they are loaded. */
    private suspend fun translateAhead() {
        val done = mutableSetOf<ReaderPage>()
        var lastSettings = ""
        while (true) {
            val plan = pagesAhead.value
            val (settings, pages) = plan
            if (settings != lastSettings) done.clear()
            lastSettings = settings
            done.retainAll(pages.toSet())
            val waiting = pages.filter { it !in done }
            val next = waiting.firstOrNull { it.status == Page.State.Ready }
            if (next == null) {
                val changes = pagesAhead.filter { it != plan }
                val loaded = waiting.map { page -> page.statusFlow.filter { it == Page.State.Ready } }
                merge(changes, *loaded.toTypedArray()).first()
                continue
            }
            done += next
            try {
                translateAhead(next)
            } catch (e: TimeoutCancellationException) {
                logcat(LogPriority.WARN, e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The page itself tells about it when it is shown
                logcat(LogPriority.WARN, e)
            }
        }
    }

    /** Translates all pages of this chapter, from the current one on, so that nothing has to wait any more. */
    fun translateChapter() {
        val chapter = getCurrentChapter() ?: return
        val pages = chapter.shownPages?.takeIf { it.isNotEmpty() } ?: return
        if (chapter.chapter.id in chapterTranslations.running.value) return
        val (before, after) = pages.partition { it.number < state.value.currentPage }
        val order = after + before
        val chapterId = chapter.chapter.id
        val title = if (incognitoMode) chapter.chapter.name else "${manga?.title}: ${chapter.chapter.name}"
        // Keeps the pages when the reader closes
        chapter.ref()
        chapterTranslations.start(chapterId, title, pages.size, onEnd = chapter::unref) { onProgress ->
            translateAll(chapter, order, onProgress)
        }
    }

    private suspend fun translateAll(
        chapter: ReaderChapter,
        pages: List<ReaderPage>,
        onProgress: (Int) -> Unit,
    ): StringResource {
        var failed = 0
        var failedInARow = 0
        pages.forEachIndexed { index, page ->
            try {
                // Many pages at once would make the translator stop answering
                if (load(page) && translateAhead(page)) delay(TRANSLATION_PAUSE)
                failedInARow = 0
            } catch (_: UnreadableLanguageException) {
                return MR.strings.translate_unreadable
            } catch (e: Exception) {
                if (e is CancellationException && e !is TimeoutCancellationException) throw e
                logcat(LogPriority.WARN, e) { "Cannot translate page ${page.number}" }
                failed++
                if (++failedInARow >= 3 || chapter.pageLoader?.isRecycled != false) {
                    return MR.strings.translate_chapter_failed
                }
                delay(TRANSLATION_PAUSE)
            }
            onProgress(index + 1)
        }
        return if (failed == 0) MR.strings.translate_chapter_done else MR.strings.translate_chapter_partly
    }

    fun stopChapterTranslation() {
        getCurrentChapter()?.let { chapterTranslations.stop(it.chapter.id) }
    }

    /** Waits until [page] is there. Turning a page stops everything that loads, so it can take a few times. */
    private suspend fun load(page: ReaderPage): Boolean {
        repeat(LOAD_ATTEMPTS) {
            val loader = page.chapter.pageLoader ?: throw IOException("The chapter is closed")
            if (loader.isRecycled) throw IOException("The chapter is closed")
            loader.loadOnly(page)
            when (val status = page.status) {
                is Page.State.Ready -> return true
                is Page.State.Error -> throw IOException("The page cannot be loaded", status.error)
                else -> delay(1.seconds)
            }
        }
        throw IOException("The page does not load")
    }

    /** Returns whether there was anything to do. */
    private suspend fun translateAhead(page: ReaderPage): Boolean {
        val stream = page.stream ?: return false
        val original = withContext(Dispatchers.IO) { stream().use { Buffer().readFrom(it) } }
        val changesWidePages = with(readerPreferences) {
            listOf(dualPageSplitPaged, dualPageSplitWebtoon, dualPageRotateToFit, dualPageRotateToFitWebtoon)
        }.any { it.get() }
        if (changesWidePages && ImageUtil.isWideImage(original)) return false
        val bytes = original.readByteString()
        if (pageTranslator.isKnown(bytes)) return false
        pageTranslator.translateAhead(bytes, originOf(page))
        return true
    }

    private fun originOf(page: ReaderPage): PageOrigin {
        val chapter = page.chapter.chapter
        val other = page.chapter.other ?: return PageOrigin(chapter.id, chapter.scanlator, source?.lang)
        // It can be in another language than the same chapter of its own source
        return PageOrigin(chapter.id xor other.source.id, other.chapter.scanlator, other.source.lang)
    }

    /**
     * Shows the [image] of [page], and its translation as soon as that is ready when translation is on. A page that
     * cannot be translated, such as without a connection for the first download, stays as it is.
     */
    suspend fun showTranslated(page: ReaderPage, image: BufferedSource, show: suspend (BufferedSource) -> Unit) {
        if (!readerPreferences.translatePages.get()) {
            page.translation = null
            return show(image)
        }
        val original = image.readByteString()
        val isKnown = pageTranslator.isKnown(original)
        if (!isKnown) show(Buffer().write(original))
        val translated = translate(original, originOf(page))
        page.translation = translated?.texts
        if (translated != null) {
            show(Buffer().write(translated.image))
        } else if (isKnown) {
            show(Buffer().write(original))
        }
    }

    private suspend fun translate(page: ByteString, origin: PageOrigin): TranslatedPage? {
        var message = MR.strings.translate_failed
        try {
            return pageTranslator.translate(page, origin)
        } catch (e: UnreadableLanguageException) {
            message = MR.strings.translate_unreadable
        } catch (e: TimeoutCancellationException) {
            logcat(LogPriority.WARN, e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e)
        }
        withContext(Dispatchers.Main) {
            val now = SystemClock.elapsedRealtime()
            if (now >= nextTranslationWarning) {
                nextTranslationWarning = now + TRANSLATION_WARNING_PAUSE
                context.toast(message)
            }
        }
        return null
    }

    fun toggleCropBorders(): Boolean {
        val isPagerType = ReadingMode.isPagerType(getMangaReadingMode())
        return if (isPagerType) {
            readerPreferences.cropBorders.toggle()
        } else {
            readerPreferences.cropBordersWebtoon.toggle()
        }
    }

    /**
     * Generate a filename for the given [manga] and [page]
     */
    private fun generateFilename(
        manga: Manga,
        page: ReaderPage,
    ): String {
        val chapter = page.chapter.chapter
        val filenameSuffix = " - ${page.number}"
        return DiskUtil.buildValidFilename(
            "${manga.title} - ${chapter.name}",
            DiskUtil.MAX_FILE_NAME_BYTES - filenameSuffix.byteSize(),
        ) + filenameSuffix
    }

    fun showMenus(visible: Boolean) {
        mutableState.update { it.copy(menuVisible = visible) }
    }

    fun showLoadingDialog() {
        mutableState.update { it.copy(dialog = Dialog.Loading) }
    }

    fun openReadingModeSelectDialog() {
        mutableState.update { it.copy(dialog = Dialog.ReadingModeSelect) }
    }

    fun openOrientationModeSelectDialog() {
        mutableState.update { it.copy(dialog = Dialog.OrientationModeSelect) }
    }

    /** @param text the translated bubble that was pressed. */
    fun openPageDialog(page: ReaderPage, text: BubbleText? = null) {
        mutableState.update { it.copy(dialog = Dialog.PageActions(page, text)) }
    }

    fun openSettingsDialog() {
        mutableState.update { it.copy(dialog = Dialog.Settings) }
    }

    /** Everything that can be shared from here: the comic, the chapter, and the page that is on the screen. */
    fun openShareDialog() {
        val page = getCurrentPage()?.takeIf { it.status == Page.State.Ready }
        mutableState.update { it.copy(dialog = Dialog.Share(page)) }
    }

    fun openCardDialog() {
        mutableState.update { it.copy(dialog = Dialog.Card) }
    }

    fun openPanelDialog(page: ReaderPage, isTranslated: Boolean) {
        mutableState.update { it.copy(dialog = Dialog.Panel(page, isTranslated)) }
    }

    private fun pageOfDialog(): ReaderPage? = when (val dialog = state.value.dialog) {
        is Dialog.PageActions -> dialog.page
        is Dialog.Share -> dialog.page
        else -> null
    }

    suspend fun loadPanel(page: ReaderPage, isTranslated: Boolean): PagePanel = withContext(Dispatchers.IO) {
        PagePanel.of(streamOf(page, isTranslated)().use { it.readBytes() })
    }

    /** Shares or saves the part of [page] that the user cut out. */
    fun exportPanel(panel: Bitmap, page: ReaderPage, isShared: Boolean) {
        val manga = manga ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (isShared) context.cacheImageDir.deleteRecursively()
                val uri = imageSaver.save(
                    image = Image.Cover(
                        bitmap = panel,
                        name = generateFilename(manga, page),
                        location = if (isShared) Location.Cache else Location.Pictures.create(),
                    ),
                )
                eventChannel.send(
                    if (isShared) Event.ShareImage(uri, page) else Event.SavedImage(SaveImageResult.Success(uri)),
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                eventChannel.send(Event.SavedImage(SaveImageResult.Error(e)))
            }
        }
    }

    /** Puts the part of [page] that the user cut out in the gallery. */
    fun likePanel(panel: Bitmap, page: ReaderPage) {
        addToGallery(page) { panelGallery.add(panel, it) }
    }

    fun likePage(page: ReaderPage, isTranslated: Boolean) {
        addToGallery(page) { panelGallery.add(streamOf(page, isTranslated), it) }
    }

    private fun addToGallery(page: ReaderPage, add: suspend (PageBookmark) -> Unit) {
        val place = bookmarkOf(page) ?: return
        viewModelScope.launch {
            try {
                add(place)
                context.toast(MR.strings.gallery_added)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                logcat(LogPriority.WARN, e) { "Could not add to the gallery" }
                context.toast(MR.strings.gallery_add_failed)
            }
        }
    }

    fun closeDialog() {
        mutableState.update { it.copy(dialog = null) }
    }

    fun setBrightnessOverlayValue(value: Int) {
        mutableState.update { it.copy(brightnessOverlayValue = value) }
    }

    /**
     * Saves the image of the selected page on the pictures directory and notifies the UI of the result.
     * There's also a notification to allow sharing the image somewhere else or deleting it.
     *
     * @param isTranslated saves it with its translation, when there is one.
     */
    fun saveImage(isTranslated: Boolean) {
        val page = pageOfDialog()
        if (page?.status != Page.State.Ready) return
        val manga = manga ?: return

        val notifier = SaveImageNotifier(context)
        notifier.onClear()

        val filename = generateFilename(manga, page)

        // Pictures directory.
        val relativePath = if (readerPreferences.folderPerManga.get()) {
            DiskUtil.buildValidFilename(
                manga.title,
            )
        } else {
            ""
        }

        // The save and its notification outlive the reader, the result event doesn't
        viewModelScope.launch {
            val result = appScope.async {
                try {
                    val uri = imageSaver.save(
                        image = Image.Page(
                            inputStream = streamOf(page, isTranslated),
                            name = filename,
                            location = Location.Pictures.create(relativePath),
                        ),
                    )
                    withContext(Dispatchers.Main) { notifier.onComplete(uri) }
                    SaveImageResult.Success(uri)
                } catch (e: Throwable) {
                    notifier.onError(e.message)
                    SaveImageResult.Error(e)
                }
            }.await()
            eventChannel.send(Event.SavedImage(result))
        }
    }

    /**
     * Shares the image of the selected page and notifies the UI with the path of the file to share.
     * The image must be first copied to the internal partition because there are many possible
     * formats it can come from, like a zipped chapter, in which case it's not possible to directly
     * get a path to the file and it has to be decompressed somewhere first. Only the last shared
     * image will be kept so it won't be taking lots of internal disk space.
     */
    fun shareImage(copyToClipboard: Boolean, isTranslated: Boolean) {
        val page = pageOfDialog()
        if (page?.status != Page.State.Ready) return
        val manga = manga ?: return

        val destDir = context.cacheImageDir

        val filename = generateFilename(manga, page)

        viewModelScope.launch(Dispatchers.IO) {
            try {
                destDir.deleteRecursively()
                val uri = imageSaver.save(
                    image = Image.Page(
                        inputStream = streamOf(page, isTranslated),
                        name = filename,
                        location = Location.Cache,
                    ),
                )
                eventChannel.send(if (copyToClipboard) Event.CopyImage(uri) else Event.ShareImage(uri, page))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                logcat(LogPriority.ERROR, e)
            }
        }
    }

    private suspend fun streamOf(page: ReaderPage, isTranslated: Boolean): () -> InputStream {
        val original = page.stream!!
        if (!isTranslated) return original
        val bytes = withContext(Dispatchers.IO) { original().use { Buffer().readFrom(it).readByteString() } }
        val translated = pageTranslator.translate(bytes, originOf(page)) ?: return original
        return { Buffer().write(translated.image).inputStream() }
    }

    /**
     * Sets the image of the selected page as cover and notifies the UI of the result.
     */
    fun setAsCover() {
        val page = pageOfDialog()
        if (page?.status != Page.State.Ready) return
        val manga = manga ?: return
        val stream = page.stream ?: return

        viewModelScope.launch {
            val result = appScope.async {
                try {
                    manga.editCover(coverManager, stream(), updateManga, coverCache)
                    if (manga.isLocal() || manga.favorite) {
                        SetAsCoverResult.Success
                    } else {
                        SetAsCoverResult.AddToLibraryFirst
                    }
                } catch (e: Exception) {
                    SetAsCoverResult.Error
                }
            }.await()
            eventChannel.send(Event.SetCoverResult(result))
        }
    }

    enum class SetAsCoverResult {
        Success,
        AddToLibraryFirst,
        Error,
    }

    sealed interface SaveImageResult {
        class Success(val uri: Uri) : SaveImageResult
        class Error(val error: Throwable) : SaveImageResult
    }

    /**
     * Starts the service that updates the last chapter read in sync services. This operation
     * will run in a background thread and errors are ignored.
     */
    private fun updateTrackChapterRead(readerChapter: ReaderChapter) {
        if (incognitoMode) return
        if (!trackPreferences.autoUpdateTrack.get()) return

        val manga = manga ?: return

        // Reading the last page and leaving right away is common, so it outlives the reader
        appScope.launch {
            trackChapter.await(context, manga.id, readerChapter.chapter.chapterNumber)
        }
    }

    /**
     * Enqueues these [chapters] to be deleted when [deletePendingChapters] is called. The download
     * manager handles persisting them across process deaths.
     */
    private suspend fun enqueueDeleteChapters(chapters: List<Chapter>) {
        val manga = manga ?: return
        downloadManager.enqueueChaptersToDelete(chapters, manga)
    }

    /**
     * Deletes all the pending chapters. This operation will run in a background thread and errors
     * are ignored.
     */
    private fun deletePendingChapters() {
        appScope.launch {
            // Progress writes started before leaving may still enqueue the chapter just finished
            progressWrites.withLock {}
            downloadManager.deletePendingChapters()
        }
    }

    @Immutable
    data class State(
        val manga: Manga? = null,
        val source: Source? = null,
        val initError: Throwable? = null,
        val viewerChapters: ViewerChapters? = null,
        val bookmarked: Boolean = false,
        val isLoadingAdjacentChapter: Boolean = false,

        /** Counted with the hidden pages. */
        val currentPage: Int = -1,

        /** How many pages of the current chapter are left out. */
        val hiddenPages: Int = 0,

        /**
         * Viewer used to display the pages (pager, webtoon, ...).
         */
        val viewer: Viewer? = null,
        val dialog: Dialog? = null,
        val menuVisible: Boolean = false,
        val autoScroll: Boolean = false,
        val autoScrollTimer: AutoScrollTimer? = null,
        val chapterTranslation: ChapterTranslations.Progress? = null,
        @IntRange(from = -100, to = 100) val brightnessOverlayValue: Int = 0,
    ) {
        val currentChapter: ReaderChapter?
            get() = viewerChapters?.currChapter

        /** Which of the [totalPages] is the current one. */
        val shownPage: Int
            get() {
                val pages = currentChapter?.shownPages
                if (pages == null || currentPage <= 0) return currentPage
                return pages.count { it.number <= currentPage }.coerceAtLeast(1)
            }

        val totalPages: Int
            get() = currentChapter?.shownPages?.size ?: -1
    }

    sealed interface Dialog {
        data object Loading : Dialog
        data object Settings : Dialog
        data object ReadingModeSelect : Dialog
        data object OrientationModeSelect : Dialog
        data class PageActions(val page: ReaderPage, val text: BubbleText? = null) : Dialog

        /** @param page null when it is not loaded. */
        data class Share(val page: ReaderPage?) : Dialog
        data object Card : Dialog
        data class Panel(val page: ReaderPage, val isTranslated: Boolean) : Dialog
        data class Story(val story: StorySoFar.Story) : Dialog
        data class ChapterError(val chapter: ReaderChapter, val error: Throwable) : Dialog

        /** @param failed the dialog to go back to when nothing is found. */
        data class FindingElsewhere(val sources: Int, val failed: ChapterError?) : Dialog
    }

    sealed interface Event {
        data object ReloadViewerChapters : Event
        data object ChapterOpened : Event
        data object PageChanged : Event
        data class SetOrientation(val orientation: Int) : Event
        data class SetCoverResult(val result: SetAsCoverResult) : Event

        data class SavedImage(val result: SaveImageResult) : Event
        data class ShareImage(val uri: Uri, val page: ReaderPage) : Event
        data class CopyImage(val uri: Uri) : Event
    }
}

private val PROGRESS_SAVE_DELAY = 2.seconds

private const val TRANSLATION_WARNING_PAUSE = 30_000L

/** Between two pages when a whole chapter is translated. */
private val TRANSLATION_PAUSE = 800.milliseconds
private const val LOAD_ATTEMPTS = 20
