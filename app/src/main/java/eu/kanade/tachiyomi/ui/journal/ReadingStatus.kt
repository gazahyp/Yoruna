package eu.kanade.tachiyomi.ui.journal

import dev.icerock.moko.resources.StringResource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR

/** What the user does with a comic, chosen by themselves. */
enum class ReadingStatus(val title: StringResource) {
    Reading(MR.strings.own_status_reading),
    Paused(MR.strings.own_status_paused),
    Dropped(MR.strings.own_status_dropped),
    Finished(MR.strings.own_status_finished),
}

/** Needs no account, stays on the phone and is part of a backup. */
@Inject
@SingleIn(AppScope::class)
class ReadingStatuses(preferenceStore: PreferenceStore) {

    /** Each one is "status|source|url". */
    private val all: Preference<Set<String>> = preferenceStore.getStringSet("own_reading_status", emptySet())

    fun changes(): Flow<Map<String, ReadingStatus>> = all.changes().map(::parse).distinctUntilChanged()

    fun changes(manga: Manga): Flow<ReadingStatus?> = changes().map { it[keyOf(manga)] }.distinctUntilChanged()

    fun get(): Map<String, ReadingStatus> = parse(all.get())

    /** @param status null when the comic has none anymore. */
    fun set(manga: Manga, status: ReadingStatus?) = set(mapOf(keyOf(manga) to status))

    /** @param changes by the key of each comic, see [keyOf]. */
    @Synchronized
    fun set(changes: Map<String, ReadingStatus?>) {
        all.getAndSet { changes.entries.fold(it) { texts, (key, status) -> changed(texts, key, status) } }
    }

    companion object {
        /** The id in the database is another one after a restore. */
        fun keyOf(manga: Manga): String = "${manga.source}|${manga.url}"

        internal fun parse(texts: Set<String>): Map<String, ReadingStatus> = texts.mapNotNull { text ->
            val status = ReadingStatus.entries.find { it.name == text.substringBefore('|') } ?: return@mapNotNull null
            text.substringAfter('|') to status
        }.toMap()

        internal fun changed(texts: Set<String>, key: String, status: ReadingStatus?): Set<String> {
            val others = texts.filterNot { it.substringAfter('|') == key }.toSet()
            return if (status == null) others else others + "${status.name}|$key"
        }
    }
}
