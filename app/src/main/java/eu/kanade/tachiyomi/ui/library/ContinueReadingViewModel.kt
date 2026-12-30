package eu.kanade.tachiyomi.ui.library

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.service.CategoryLock
import tachiyomi.domain.chapter.interactor.GetChapter
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.history.interactor.GetNextChapters
import tachiyomi.domain.manga.model.MangaCover
import kotlin.time.Duration.Companion.seconds

/** The titles that were read last, for the big card on top of the library. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class ContinueReadingViewModel(
    getHistory: GetHistory,
    categoryLock: CategoryLock,
    private val getChapter: GetChapter,
    private val getNextChapters: GetNextChapters,
) : ViewModel() {

    val items: StateFlow<List<Item>> = categoryLock.visible(getHistory.subscribe("")) { it.mangaId }
        .map { history ->
            history.distinctBy { it.mangaId }
                .take(MAX_ITEMS)
                .map {
                    val chapter = getChapter.await(it.chapterId)
                    Item(
                        mangaId = it.mangaId,
                        chapterId = it.chapterId,
                        title = it.title,
                        chapterNumber = it.chapterNumber,
                        page = chapter?.lastPageRead?.plus(1) ?: 1,
                        isChapterRead = chapter?.read == true,
                        cover = it.coverData,
                    )
                }
        }
        .distinctUntilChanged()
        .catch { logcat(LogPriority.ERROR, it) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds.inWholeMilliseconds), emptyList())

    /** The chapter to open: the same one while it is unfinished, else the next one. */
    suspend fun getChapterToOpen(item: Item): Chapter? {
        return getNextChapters.await(item.mangaId, item.chapterId, onlyUnread = false).firstOrNull()
    }

    @Immutable
    data class Item(
        val mangaId: Long,
        val chapterId: Long,
        val title: String,
        val chapterNumber: Double,
        val page: Int,
        val isChapterRead: Boolean,
        val cover: MangaCover,
    )
}

private const val MAX_ITEMS = 5
