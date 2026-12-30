package eu.kanade.tachiyomi.ui.reader.model

import eu.kanade.tachiyomi.ui.reader.loader.OtherSources
import eu.kanade.tachiyomi.ui.reader.loader.PageLoader
import kotlinx.coroutines.flow.MutableStateFlow
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter
import kotlin.math.abs

data class ReaderChapter(private val loadedChapter: Chapter) {

    /**
     * The chapter as it currently stands, which drifts from [loadedChapter] as the reader records
     * progress against it. Equality stays on the chapter it was loaded with, so a chapter held by
     * the viewers keeps comparing equal to itself while being read.
     */
    var chapter: Chapter = loadedChapter
        private set

    val stateFlow = MutableStateFlow<State>(State.Wait)
    var state: State
        get() = stateFlow.value
        set(value) {
            stateFlow.value = value
        }

    val pages: List<ReaderPage>?
        get() = (state as? State.Loaded)?.pages

    /** The pages that the viewers show: all but the hidden ones, unless nothing would be left. */
    val shownPages: List<ReaderPage>?
        get() = pages?.let { pages -> pages.filterNot { it.isHidden }.ifEmpty { pages } }

    val hiddenPages: Int
        get() = pages.orEmpty().size - shownPages.orEmpty().size

    var pageLoader: PageLoader? = null

    var requestedPage: Int = 0

    /** The chapter of another source that the pages come from, when its own source can't open it. */
    var other: OtherSources.Match? = null
        private set

    /** The other sources that this chapter was opened from, so that a next search goes past them. */
    val tried = mutableSetOf<Long>()

    private var references = 0

    /** The shown page at [index], or the one closest to it when that one is hidden or was never there. */
    fun pageNear(index: Int): ReaderPage? =
        shownPages?.minWithOrNull(compareBy({ abs(it.index - index) }, { -it.index }))

    fun update(transform: (Chapter) -> Chapter) {
        chapter = transform(chapter)
    }

    /**
     * Makes the pages come from [match] the next time this chapter loads.
     */
    fun openFrom(match: OtherSources.Match) {
        pageLoader?.recycle()
        pageLoader = null
        other = match
        tried += match.source.id
        state = State.Wait
    }

    fun ref() {
        references++
    }

    fun unref() {
        references--
        if (references == 0) {
            if (pageLoader != null) {
                logcat { "Recycling chapter ${chapter.name}" }
            }
            pageLoader?.recycle()
            pageLoader = null
            state = State.Wait
        }
    }

    sealed interface State {
        data object Wait : State
        data object Loading : State
        data class Error(val error: Throwable) : State
        data class Loaded(val pages: List<ReaderPage>) : State
    }
}
