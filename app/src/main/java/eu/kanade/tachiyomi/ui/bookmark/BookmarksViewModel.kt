package eu.kanade.tachiyomi.ui.bookmark

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.tachiyomi.ui.journal.GalleryItem
import eu.kanade.tachiyomi.ui.journal.PanelGallery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.category.service.CategoryLock
import tachiyomi.domain.chapter.interactor.GetBookmarkedChaptersByMangaId
import tachiyomi.domain.chapter.interactor.GetChapter
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.interactor.GetMangaByUrlAndSourceId
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.manga.model.asMangaCover
import java.io.File
import kotlin.time.Duration.Companion.seconds

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class BookmarksViewModel(
    private val store: PageBookmarkStore,
    private val getManga: GetMangaByUrlAndSourceId,
    private val getChapter: GetChapter,
    private val panelGallery: PanelGallery,
    getLibraryManga: GetLibraryManga,
    getBookmarkedChapters: GetBookmarkedChaptersByMangaId,
    categoryLock: CategoryLock,
) : ViewModel() {

    /** Null while loading. */
    val pages: StateFlow<List<PageItem>?> = combine(store.bookmarks.changes(), categoryLock.hidden, ::Pair)
        .map { (bookmarks, hidden) ->
            bookmarks.filterNot { hidden.contains(it.source, it.mangaUrl) }.map { bookmark ->
                val preview = store.previewFile(bookmark).takeIf(File::exists)
                PageItem(
                    bookmark = bookmark,
                    image = preview ?: getManga.await(bookmark.mangaUrl, bookmark.source)?.asMangaCover(),
                )
            }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds.inWholeMilliseconds), null)

    /** Null while loading. */
    val chapters: StateFlow<List<ChapterItem>?> = categoryLock.visible(getLibraryManga.subscribe()) { it.id }
        .map { library ->
            library.filter { it.hasBookmarks }
                .sortedBy { it.manga.title.lowercase() }
                .flatMap { item ->
                    getBookmarkedChapters.await(item.id)
                        .sortedBy { it.chapterNumber }
                        .map { ChapterItem(it, item.manga.title, item.manga.asMangaCover()) }
                }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds.inWholeMilliseconds), null)

    /** Null while loading. */
    val gallery: StateFlow<List<GalleryItem>?> = combine(panelGallery.items(), categoryLock.hidden) { items, hidden ->
        items.filterNot { hidden.contains(it.place.source, it.place.mangaUrl) }
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds.inWholeMilliseconds), null)

    fun fileOf(item: GalleryItem): File = panelGallery.fileOf(item)

    fun remove(item: GalleryItem) {
        viewModelScope.launch(Dispatchers.IO) { panelGallery.remove(item) }
    }

    /** The chapter of [bookmark], or null when it's no longer known. */
    suspend fun findChapter(bookmark: PageBookmark): Chapter? = withContext(Dispatchers.IO) {
        getManga.await(bookmark.mangaUrl, bookmark.source)?.let { getChapter.await(bookmark.chapterUrl, it.id) }
    }

    fun remove(bookmark: PageBookmark) {
        viewModelScope.launch(Dispatchers.IO) { store.remove(bookmark) }
    }

    /** [image] is what Coil can load: a saved picture of the page, or else the cover. */
    @Immutable
    data class PageItem(val bookmark: PageBookmark, val image: Any?)

    @Immutable
    data class ChapterItem(val chapter: Chapter, val title: String, val cover: MangaCover)
}
