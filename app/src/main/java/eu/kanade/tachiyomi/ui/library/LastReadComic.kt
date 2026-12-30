package eu.kanade.tachiyomi.ui.library

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import eu.kanade.domain.manga.SecretManga
import eu.kanade.presentation.util.formatChapterNumber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.service.CategoryLock
import tachiyomi.domain.chapter.interactor.GetChapter
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.i18n.MR
import tachiyomi.presentation.widget.ContinueReading

/** The comic for the home screen, where everybody can see it: never a secret one, nor one of a locked category. */
@Inject
@ContributesBinding(AppScope::class)
class LastReadComic(
    private val context: Context,
    private val getHistory: GetHistory,
    private val getChapter: GetChapter,
    private val getManga: GetManga,
    private val categoryLock: CategoryLock,
    private val secretManga: SecretManga,
) : ContinueReading {

    override fun subscribe(): Flow<ContinueReading.Item?> {
        return combine(getHistory.subscribe(""), categoryLock.locked) { history, locked ->
            locked.visible(history) { it.mangaId }
        }
            .map { history ->
                history.distinctBy { it.mangaId }
                    .firstOrNull { entry -> getManga.await(entry.mangaId)?.let { it !in secretManga } == true }
                    ?.toItem()
            }
            .distinctUntilChanged()
            .catch {
                logcat(LogPriority.ERROR, it)
                emit(null)
            }
            .flowOn(Dispatchers.IO)
    }

    private suspend fun HistoryWithRelations.toItem() = ContinueReading.Item(
        mangaId = mangaId,
        chapterId = chapterId,
        title = title,
        progress = progressText(),
        cover = coverData,
    )

    private suspend fun HistoryWithRelations.progressText(): String {
        val chapter = getChapter.await(chapterId)
        if (chapter?.read == true) return context.stringResource(MR.strings.continue_next_chapter)
        val page = (chapter?.lastPageRead?.toInt() ?: 0) + 1
        val pageText = context.stringResource(MR.strings.bookmark_page_number, page)
        if (chapterNumber < 0) return pageText
        val number = formatChapterNumber(chapterNumber)
        return "${context.stringResource(MR.strings.display_mode_chapter, number)} \u2022 $pageText"
    }
}
