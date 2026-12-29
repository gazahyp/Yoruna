package eu.kanade.domain.manga

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.source.interactor.GetIncognitoState
import eu.kanade.domain.ui.UiPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.domain.manga.model.Manga

/**
 * Entries that the user reads in secret. Nothing about them leaves the phone: no trackers, lists, cards, or
 * questions to other sites. The reading progress on the phone goes on as usual.
 */
@Inject
@SingleIn(AppScope::class)
class SecretManga(
    private val preferences: UiPreferences,
    private val getIncognitoState: GetIncognitoState,
) {
    operator fun contains(manga: Manga): Boolean = keyOf(manga) in preferences.secretManga.get()

    fun changes(manga: Manga): Flow<Boolean> {
        return preferences.secretManga.changes().map { keyOf(manga) in it }.distinctUntilChanged()
    }

    fun set(manga: Manga, isSecret: Boolean) {
        preferences.secretManga.getAndSet { if (isSecret) it + keyOf(manga) else it - keyOf(manga) }
    }

    /** Also true for every entry while the user reads incognito. */
    suspend fun isHidden(manga: Manga): Boolean = manga in this || getIncognitoState.await(manga.source)

    fun isHiddenAsFlow(manga: Manga): Flow<Boolean> {
        return combine(changes(manga), getIncognitoState.subscribe(manga.source)) { isSecret, isIncognito ->
            isSecret || isIncognito
        }
            .distinctUntilChanged()
    }

    private companion object {
        /** The id in the database is another one after a restore. */
        fun keyOf(manga: Manga) = "${manga.source}|${manga.url}"
    }
}
