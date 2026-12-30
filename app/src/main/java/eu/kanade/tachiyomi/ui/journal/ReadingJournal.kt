package eu.kanade.tachiyomi.ui.journal

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.data.backup.models.BackupJournal
import eu.kanade.tachiyomi.data.backup.models.BackupJournalEntry
import eu.kanade.tachiyomi.data.backup.models.BackupJournalRemoval
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.history.repository.HistoryRepository
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import java.time.DateTimeException
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import kotlin.time.Instant

/**
 * What was read of one comic on one day.
 *
 * @param chapters how many were finished.
 * @param time when this changed last, or 0 when it was taken from the history.
 */
@Serializable
data class JournalEntry(
    val source: Long,
    val url: String,
    val title: String,
    val millis: Long = 0,
    val chapters: Int = 0,
    val time: Long = 0,
) {
    /** The id in the database is another one after a restore. */
    val key: String get() = "$source|$url"
}

/** The entries of a month, by day of the month. */
typealias JournalMonth = Map<Int, List<JournalEntry>>

/**
 * Which comics the user read on each day. The history only knows the last time of every chapter.
 *
 * Every phone of the user keeps a journal of its own, and a copy of the others after they synced.
 */
@Inject
@SingleIn(AppScope::class)
class ReadingJournal(
    private val preferenceStore: PreferenceStore,
    private val historyRepository: HistoryRepository,
    private val getManga: GetManga,
) {
    private val importLock = Mutex()
    private val isImported = preferenceStore.getBoolean(Preference.appStateKey("reading_journal_imported"), false)

    /** A phone that gets a backup of another one goes on with its own journal, next to that of the other. */
    private val phone: String by lazy {
        val id = preferenceStore.getString(Preference.appStateKey("reading_journal_phone"), "")
        id.get().ifEmpty { UUID.randomUUID().toString().also(id::set) }
    }

    /** When the user removed a comic, by its key, or [EVERYTHING]. */
    private val removed = preference(REMOVED, emptyMap(), MapSerializer(String.serializer(), Long.serializer()))

    /** Each month is its own preference, so a page turn doesn't write years of reading again. */
    private fun own(month: YearMonth) = preference(OWN + month, emptyMap(), monthSerializer)

    /** By phone. */
    private fun others(month: YearMonth) =
        preference(OTHERS + month, emptyMap(), MapSerializer(String.serializer(), monthSerializer))

    /** What the user read on all of their phones. */
    fun get(month: YearMonth): JournalMonth = total(others(month).get().values + own(month).get())

    fun changes(month: YearMonth): Flow<JournalMonth> {
        return combine(own(month).changes(), others(month).changes()) { own, others -> total(others.values + own) }
    }

    @Synchronized
    fun add(manga: Manga, millis: Long = 0, chapters: Int = 0, day: LocalDate = LocalDate.now()) {
        if (millis <= 0 && chapters <= 0) return
        val preference = own(YearMonth.from(day))
        val new = JournalEntry(
            source = manga.source,
            url = manga.url,
            title = manga.title,
            millis = millis.coerceAtLeast(0),
            chapters = chapters,
            time = System.currentTimeMillis(),
        )
        preference.set(preference.get().added(day.dayOfMonth, new))
    }

    /** Forgets a comic on every day, because the user removed it from the history. */
    @Synchronized
    fun remove(manga: Manga) {
        val key = "${manga.source}|${manga.url}"
        removed.set(removed.get() + (key to System.currentTimeMillis()))
        change { _, entry -> entry.key != key }
    }

    /** Forgets everything. */
    @Synchronized
    fun clear() {
        removed.set(mapOf(EVERYTHING to System.currentTimeMillis()))
        change { _, _ -> false }
    }

    private fun change(isKept: (LocalDate, JournalEntry) -> Boolean) {
        months().forEach { month ->
            val own = own(month)
            own.get().let { all ->
                val kept = all.kept(month, isKept)
                if (kept.isEmpty()) {
                    own.delete()
                } else if (kept != all) {
                    own.set(kept)
                }
            }
            val others = others(month)
            others.get().let { all ->
                val kept = all.mapValues { it.value.kept(month, isKept) }.filterValues { it.isNotEmpty() }
                if (kept.isEmpty()) {
                    others.delete()
                } else if (kept != all) {
                    others.set(kept)
                }
            }
        }
    }

    private fun months(): Set<YearMonth> = preferenceStore.getAll().keys.mapNotNullTo(HashSet()) { monthOf(it) }

    /** The journal of every phone, for a backup or another phone. */
    @Synchronized
    fun journals(): List<BackupJournal> {
        val entries = LinkedHashMap<String, MutableList<BackupJournalEntry>>()
        months().sorted().forEach { month ->
            (others(month).get() + (phone to own(month).get())).forEach { (phone, days) ->
                days.filterKeys { month.isValidDay(it) }.forEach { (day, read) ->
                    val date = month.atDay(day).toEpochDay()
                    read.mapTo(entries.getOrPut(phone) { mutableListOf() }) {
                        BackupJournalEntry(date, it.source, it.url, it.title, it.millis, it.chapters, it.time)
                    }
                }
            }
        }
        return entries.filterValues { it.isNotEmpty() }.map { (phone, read) -> BackupJournal(phone, read) }
    }

    fun removals(): List<BackupJournalRemoval> = removed.get().map { (key, time) -> BackupJournalRemoval(key, time) }

    /** Adds what the phones wrote since the last sync, and forgets what was removed on one of them. */
    @Synchronized
    fun sync(journals: List<BackupJournal>, removals: List<BackupJournalRemoval>) {
        val now = System.currentTimeMillis()
        // A clock that goes wrong on one phone must not remove what is read later on
        removed.set(removed.get().merged(removals.associate { it.key to it.time.coerceAtMost(now) }, now))
        merge(journals)
        val removed = removed.get()
        change { day, entry -> !removed.includes(entry, day) }
    }

    /** Brings back what is in a backup, also when the user removed it since then. */
    @Synchronized
    fun restore(journals: List<BackupJournal>) {
        val now = System.currentTimeMillis()
        val removed = removed.get()
        merge(journals) { day, entry -> if (removed.includes(entry, day)) entry.copy(time = now) else entry }
    }

    /** Backups of Yoruna 1.8.0 have the journal among the settings. */
    fun restoreOld(settings: Map<String, String>) {
        val entries = settings.flatMap { (key, text) ->
            val month = monthOf(key)?.takeIf { key.startsWith(OWN) } ?: return@flatMap emptyList()
            val days = try {
                json.decodeFromString(monthSerializer, text)
            } catch (e: SerializationException) {
                logcat(LogPriority.WARN, e) { "Could not read the journal of a backup" }
                return@flatMap emptyList()
            }
            days.filterKeys { month.isValidDay(it) }.flatMap { (day, read) ->
                val date = month.atDay(day).toEpochDay()
                read.map { BackupJournalEntry(date, it.source, it.url, it.title, it.millis, it.chapters) }
            }
        }
        if (entries.isNotEmpty()) restore(listOf(BackupJournal(OLD_BACKUP, entries)))
    }

    private fun merge(
        journals: List<BackupJournal>,
        change: (LocalDate, JournalEntry) -> JournalEntry = { _, entry -> entry },
    ) {
        journals.filter { it.phone.isNotEmpty() }.forEach { journal ->
            journal.entries.filter { it.day in DAYS }
                .map { LocalDate.ofEpochDay(it.day) to it }
                .groupBy { (day, _) -> YearMonth.from(day) }
                .forEach { (month, read) ->
                    val theirs = read.groupBy(
                        keySelector = { (day, _) -> day.dayOfMonth },
                        valueTransform = { (day, it) ->
                            change(day, JournalEntry(it.source, it.url, it.title, it.millis, it.chapters, it.time))
                        },
                    )
                    if (journal.phone == phone) {
                        own(month).set(newest(own(month).get(), theirs))
                    } else {
                        val all = others(month).get()
                        others(month).set(all + (journal.phone to newest(all[journal.phone].orEmpty(), theirs)))
                    }
                }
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
            val known = get(yearMonth)
            // A day that a journal wrote itself is more exact
            val added = entries.filter { it.first.dayOfMonth !in known }
                .fold(own(yearMonth).get()) { month, (day, entry) -> month.added(day.dayOfMonth, entry) }
            own(yearMonth).set(added)
        }
    }

    private fun <T> preference(key: String, defaultValue: T, serializer: KSerializer<T>): Preference<T> {
        return preferenceStore.getObjectFromString(
            key = key,
            defaultValue = defaultValue,
            serializer = { json.encodeToString(serializer, it) },
            deserializer = { json.decodeFromString(serializer, it) },
        )
    }

    companion object {
        private const val OWN = "reading_journal_"
        private const val OTHERS = "shared_journal_"
        private const val REMOVED = "removed_from_journal"
        internal const val EVERYTHING = "*"
        private const val OLD_BACKUP = "backup"
        private const val KEPT_REMOVALS = 365L * 24 * 60 * 60 * 1000
        private val DAYS = 0L..100_000L
        private val json = Json { ignoreUnknownKeys = true }
        private val monthSerializer = MapSerializer(Int.serializer(), ListSerializer(JournalEntry.serializer()))

        /** Whether a setting belongs to the journal, which backups have on its own. */
        fun isKey(key: String): Boolean = key == REMOVED || key.startsWith(OWN) || key.startsWith(OTHERS)

        private fun monthOf(key: String): YearMonth? {
            val month = key.removePrefix(OWN).removePrefix(OTHERS)
            if (month.length == key.length) return null
            return try {
                YearMonth.parse(month)
            } catch (_: DateTimeException) {
                null
            }
        }

        private fun Instant.toDay(zone: ZoneId): LocalDate {
            return java.time.Instant.ofEpochMilli(toEpochMilliseconds()).atZone(zone).toLocalDate()
        }

        private fun JournalMonth.kept(month: YearMonth, isKept: (LocalDate, JournalEntry) -> Boolean): JournalMonth {
            return filterKeys { month.isValidDay(it) }
                .mapValues { (day, entries) -> entries.filter { isKept(month.atDay(day), it) } }
                .filterValues { it.isNotEmpty() }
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

        /**
         * Sums up the journals of several phones. What comes from the history has no time and counts only once, since
         * all of them know the same history.
         */
        internal fun total(phones: List<JournalMonth>): JournalMonth {
            val filled = phones.filter { it.isNotEmpty() }
            if (filled.size < 2) return filled.firstOrNull().orEmpty()
            return filled.flatMap { it.keys }.distinct().associateWith { day ->
                filled.flatMap { it[day].orEmpty() }.groupBy { it.key }.map { (_, same) ->
                    val (read, imported) = same.partition { it.time > 0 }
                    same.last().copy(
                        millis = maxOf(read.sumOf { it.millis }, imported.maxOfOrNull { it.millis } ?: 0),
                        chapters = maxOf(read.sumOf { it.chapters }, imported.maxOfOrNull { it.chapters } ?: 0),
                    )
                }
            }
        }

        /** Two copies of the journal of one phone. An entry only grows, so the newer one has everything. */
        internal fun newest(one: JournalMonth, other: JournalMonth): JournalMonth {
            return (one.keys + other.keys).associateWith { day ->
                (one[day].orEmpty() + other[day].orEmpty()).groupBy { it.key }.map { (_, copies) ->
                    copies.maxWith(compareBy({ it.time }, { it.millis }, { it.chapters }))
                }
            }
        }

        /** Keeps the last removal of each comic, for as long as a phone can take to hear of it. */
        internal fun Map<String, Long>.merged(other: Map<String, Long>, now: Long): Map<String, Long> {
            return (keys + other.keys).associateWith { maxOf(this[it] ?: 0, other[it] ?: 0) }
                .filterValues { it > now - KEPT_REMOVALS }
        }

        /** Whether [entry] was removed after it was written. */
        internal fun Map<String, Long>.includes(
            entry: JournalEntry,
            day: LocalDate,
            zone: ZoneId = ZoneId.systemDefault(),
        ): Boolean {
            val removedAt = maxOf(this[entry.key] ?: 0, this[EVERYTHING] ?: 0)
            val written = entry.time.takeIf { it > 0 } ?: day.atStartOfDay(zone).toInstant().toEpochMilli()
            return written <= removedAt
        }
    }
}
