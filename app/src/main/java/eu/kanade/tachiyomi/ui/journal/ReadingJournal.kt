package eu.kanade.tachiyomi.ui.journal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.history.repository.HistoryRepository
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.time.Instant

/**
 * What was read of one comic on one day.
 *
 * @param chapters how many were finished.
 */
@Serializable
data class JournalEntry(
    val source: Long,
    val url: String,
    val title: String,
    val millis: Long = 0,
    val chapters: Int = 0,
) {
    /** The id in the database is another one after a restore. */
    val key: String get() = "$source|$url"
}

/** The entries of a month, by day of the month. */
typealias JournalMonth = Map<Int, List<JournalEntry>>

/** Which comics the user read on each day. The history only knows the last time of every chapter. */
@Inject
@SingleIn(AppScope::class)
class ReadingJournal(
    private val preferenceStore: PreferenceStore,
    private val historyRepository: HistoryRepository,
    private val getManga: GetManga,
) {
    private val importLock = Mutex()
    private val isImported = preferenceStore.getBoolean(Preference.appStateKey("reading_journal_imported"), false)

    /** Each month is its own preference, so a page turn doesn't write years of reading again. */
    fun month(month: YearMonth): Preference<JournalMonth> = preferenceStore.getObjectFromString(
        key = "$MONTH$month",
        defaultValue = emptyMap(),
        serializer = { json.encodeToString(serializer, it) },
        deserializer = { json.decodeFromString(serializer, it) },
    )

    @Synchronized
    fun add(manga: Manga, millis: Long = 0, chapters: Int = 0, day: LocalDate = LocalDate.now()) {
        if (millis <= 0 && chapters <= 0) return
        val preference = month(YearMonth.from(day))
        val new = JournalEntry(manga.source, manga.url, manga.title, millis.coerceAtLeast(0), chapters)
        preference.set(preference.get().added(day.dayOfMonth, new))
    }

    /** Forgets a comic on every day, because the user removed it from the history. */
    fun remove(manga: Manga) = change { entries -> entries.filterNot { it.key == "${manga.source}|${manga.url}" } }

    /** Forgets everything. */
    fun clear() = change { emptyList() }

    @Synchronized
    private fun change(keep: (List<JournalEntry>) -> List<JournalEntry>) {
        preferenceStore.getAll().keys.filter { it.startsWith(MONTH) }.forEach { key ->
            val preference = month(YearMonth.parse(key.removePrefix(MONTH)))
            val kept = preference.get().mapValues { (_, entries) -> keep(entries) }.filterValues { it.isNotEmpty() }
            if (kept.isEmpty()) preference.delete() else preference.set(kept)
        }
    }

    /** Fills the days from before the journal existed with what the history still knows. */
    suspend fun importHistory() = withContext(Dispatchers.IO) {
        importLock.withLock {
            if (isImported.get()) return@withLock
            val zone = ZoneId.systemDefault()
            val ids = historyRepository.getReadDurationPerManga().keys.toList()
            val found = historyRepository.getHistoryByMangaIds(ids).flatMap { (mangaId, history) ->
                val manga = getManga.await(mangaId) ?: return@flatMap emptyList()
                history.mapNotNull { row ->
                    val day = row.readAt?.takeIf { it.toEpochMilliseconds() > 0 }?.toDay(zone) ?: return@mapNotNull null
                    day to JournalEntry(manga.source, manga.url, manga.title, row.readDuration.coerceAtLeast(0), 1)
                }
            }
            fill(found)
            isImported.set(true)
        }
    }

    @Synchronized
    private fun fill(found: List<Pair<LocalDate, JournalEntry>>) {
        found.groupBy { YearMonth.from(it.first) }.forEach { (yearMonth, entries) ->
            val preference = month(yearMonth)
            val known = preference.get()
            // A day that the journal wrote itself is more exact
            val added = entries.filter { it.first.dayOfMonth !in known }
                .fold(known) { month, (day, entry) -> month.added(day.dayOfMonth, entry) }
            preference.set(added)
        }
    }

    companion object {
        private const val MONTH = "reading_journal_"
        private val json = Json { ignoreUnknownKeys = true }
        private val serializer = MapSerializer(Int.serializer(), ListSerializer(JournalEntry.serializer()))

        private fun Instant.toDay(zone: ZoneId): LocalDate {
            return java.time.Instant.ofEpochMilli(toEpochMilliseconds()).atZone(zone).toLocalDate()
        }

        internal fun JournalMonth.added(day: Int, new: JournalEntry): JournalMonth {
            val entries = this[day].orEmpty()
            val old = entries.find { it.key == new.key }
            val updated = if (old == null) {
                entries + new
            } else {
                val sum = new.copy(millis = old.millis + new.millis, chapters = old.chapters + new.chapters)
                entries.map { if (it === old) sum else it }
            }
            return this + (day to updated)
        }
    }
}
