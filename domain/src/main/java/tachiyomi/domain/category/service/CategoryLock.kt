package tachiyomi.domain.category.service

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import mihon.core.metro.AppCoroutineScope
import tachiyomi.domain.category.model.CategoryManga
import tachiyomi.domain.category.repository.CategoryRepository
import tachiyomi.domain.library.service.LibraryPreferences

/**
 * Hides the comics of the categories that the user locked, wherever their titles or covers would show up. Opening the
 * lock opens all of these categories, and the app closes it again when it leaves the screen.
 */
@Inject
@SingleIn(AppScope::class)
class CategoryLock(
    private val categoryRepository: CategoryRepository,
    private val libraryPreferences: LibraryPreferences,
    @AppCoroutineScope scope: CoroutineScope,
) {
    private val isOpen = MutableStateFlow(false)

    /** Known while the lock is open too, so that closing it hides everything at once. Null until the first answer. */
    private val members: StateFlow<HiddenManga?> = libraryPreferences.lockedCategories.changes()
        .map { it.toIds() }
        .distinctUntilChanged()
        .flatMapLatest { ids ->
            if (ids.isEmpty()) {
                flowOf(HiddenManga.None)
            } else {
                categoryRepository.getMangaByCategoryIdsAsFlow(ids).map(HiddenManga::of)
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** The comics of all locked categories. Widgets go by this, because they stay after the app closed. */
    val locked: Flow<HiddenManga> = members.filterNotNull()

    /** The comics that nothing in the app may show right now. */
    val hidden: Flow<HiddenManga> = combine(locked, isOpen) { members, isOpen ->
        if (isOpen) HiddenManga.None else members
    }
        .distinctUntilChanged()

    /** The categories that the user has to open first. */
    val closedCategories: Flow<Set<Long>> = combine(
        libraryPreferences.lockedCategories.changes(),
        isOpen,
    ) { categories, isOpen -> if (isOpen) emptySet() else categories.toIds() }
        .distinctUntilChanged()

    /** Only after the user proved to be the owner of the phone. */
    fun open() {
        isOpen.value = true
    }

    fun close() {
        isOpen.value = false
    }

    /**
     * For places that can't wait, and that stay after the app closed, such as notifications. As long as it isn't known
     * which comics are locked, all of them are.
     */
    fun isLocked(mangaId: Long): Boolean {
        return members.value?.let { mangaId in it.ids } ?: libraryPreferences.lockedCategories.get().isNotEmpty()
    }

    /** Like [isLocked], but only as long as the user didn't open the lock. */
    fun isHidden(mangaId: Long): Boolean = !isOpen.value && isLocked(mangaId)

    fun isHiddenAsFlow(mangaId: Long): Flow<Boolean> = hidden.map { mangaId in it.ids }.distinctUntilChanged()

    /** [items] without those of hidden comics. Sends another list when the lock opens or closes. */
    fun <T> visible(items: Flow<List<T>>, mangaId: (T) -> Long): Flow<List<T>> =
        combine(items, hidden) { list, hidden -> hidden.visible(list, mangaId) }

    suspend fun <T> visible(items: List<T>, mangaId: (T) -> Long): List<T> = hidden.first().visible(items, mangaId)

    private fun Set<String>.toIds(): Set<Long> = mapNotNullTo(mutableSetOf()) { it.toLongOrNull() }
}

/**
 * @param keys the same comics as [ids], as "source|url". What is kept outside of the database knows them by this.
 */
data class HiddenManga(val ids: Set<Long>, val keys: Set<String>) {

    fun contains(source: Long, url: String): Boolean = "$source|$url" in keys

    fun <T> visible(items: List<T>, mangaId: (T) -> Long): List<T> =
        if (ids.isEmpty()) items else items.filterNot { mangaId(it) in ids }

    companion object {
        val None = HiddenManga(emptySet(), emptySet())

        internal fun of(comics: List<CategoryManga>) = HiddenManga(
            ids = comics.mapTo(mutableSetOf()) { it.mangaId },
            keys = comics.mapTo(mutableSetOf()) { "${it.source}|${it.url}" },
        )
    }
}
