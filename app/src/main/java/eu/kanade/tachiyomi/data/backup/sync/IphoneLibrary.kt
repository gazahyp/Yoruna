package eu.kanade.tachiyomi.data.backup.sync

import eu.kanade.tachiyomi.data.backup.sync.IphoneLibrary.Entry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Instant

/**
 * The sync file of Yoruna for iPhone, field by field as its app writes it. Comics and chapters go by their ids at
 * MangaDex. Times are seconds since 2001.
 */
@Serializable
data class IphoneLibrary(val app: String = "", val version: Int = 1, val entries: List<Entry> = emptyList()) {

    @Serializable
    data class Comic(
        val id: String,
        val origin: String = MANGADEX,
        val title: String,
        val author: String = "",
        val summary: String = "",
        val status: String = "",
        val tags: List<String> = emptyList(),
        val cover: String? = null,
    )

    @Serializable
    data class Chapter(
        val id: String,
        val number: String = "",
        val title: String = "",
        val language: String = "",
        val group: String = "",
        val date: Double? = null,
    )

    @Serializable
    data class Entry(
        val manga: Comic,
        val isSaved: Boolean = false,
        val readChapters: Set<String> = emptySet(),
        /** The page the reader stopped at, by chapter. */
        val pages: Map<String, Int> = emptyMap(),
        val lastChapter: Chapter? = null,
        val lastRead: Double? = null,
        val localChapters: List<Chapter> = emptyList(),
        // These tell which phone has the last word
        val savedChange: Double? = null,
        val historyCleared: Double? = null,
        val readChanges: Map<String, Double>? = null,
    ) {
        /** Joins two phones in the way the iPhone app does it. */
        fun merged(other: Entry): Entry {
            val isOlder = (lastRead ?: NEVER) < (other.lastRead ?: NEVER)
            val (newest, oldest) = if (isOlder) other to this else this to other
            val savedChange = listOfNotNull(savedChange, other.savedChange).maxOrNull()
            val changes = readChanges.orEmpty().toMutableMap()
            other.readChanges.orEmpty().forEach { (chapter, time) -> changes.merge(chapter, time, ::maxOf) }
            val read = (readChapters + other.readChapters).filterTo(mutableSetOf()) { chapter ->
                val change = changes[chapter] ?: return@filterTo true
                chapter in (if (readChanges?.get(chapter) == change) this else other).readChapters
            }
            val cleared = listOfNotNull(historyCleared, other.historyCleared).maxOrNull()
            val isCleared = cleared != null && (newest.lastRead ?: NEVER) <= cleared
            return newest.copy(
                isSaved = when (savedChange) {
                    null -> isSaved || other.isSaved
                    this.savedChange -> isSaved
                    else -> other.isSaved
                },
                savedChange = savedChange,
                readChapters = read,
                readChanges = changes.ifEmpty { null },
                pages = oldest.pages.filterKeys { it !in read } + newest.pages,
                historyCleared = cleared,
                lastRead = newest.lastRead.takeUnless { isCleared },
                lastChapter = newest.lastChapter.takeUnless { isCleared },
            )
        }
    }

    /** What this phone had when it last synced, so that what changed since then can be told from what never was. */
    @Serializable
    data class Known(
        val isSaved: Boolean = false,
        val read: Set<String> = emptySet(),
        /** Of the chapters that are not read yet. */
        val pages: Map<String, Int> = emptyMap(),
        val lastRead: Double? = null,
        /** Chapters that the source of this phone does not have, such as those in another language. */
        val missing: Set<String> = emptySet(),
    )

    /** A comic as it is in the database of this phone. */
    class Local(
        val manga: Comic,
        val state: Known,
        val chapters: Set<String> = emptySet(),
        val savedAt: Double? = null,
        val readAt: Map<String, Double> = emptyMap(),
        val lastChapter: Chapter? = null,
    )

    /** What this phone has to do to be like the other one. */
    data class Changes(
        val isSaved: Boolean? = null,
        val read: Set<String> = emptySet(),
        val unread: Set<String> = emptySet(),
        val pages: Map<String, Int> = emptyMap(),
        val lastRead: Double? = null,
        val clearsHistory: Boolean = false,
    )

    companion object {
        const val APP = "Yoruna iPhone"
        const val MANGADEX = "mangaDex"
        private const val NEVER = Double.NEGATIVE_INFINITY
        private const val YEAR_2001 = 978_307_200_000L

        private val json = Json {
            ignoreUnknownKeys = true
            // The iPhone refuses a file where one of them is missing
            encodeDefaults = true
            explicitNulls = false
        }

        fun parse(text: String): IphoneLibrary = json.decodeFromString<IphoneLibrary>(text).also {
            require(it.app == APP) { "Not a sync file of an iPhone" }
        }

        fun write(library: IphoneLibrary): String = json.encodeToString(library.copy(app = APP))

        fun time(instant: Instant): Double = (instant.toEpochMilliseconds() - YEAR_2001) / 1000.0

        fun instant(time: Double): Instant = Instant.fromEpochMilliseconds((time * 1000).toLong() + YEAR_2001)

        /**
         * The entry that this phone hands over: [base], which is how the last sync left it, with what was done on this
         * phone since then. [local] is null when the comic is not in the database.
         */
        fun describe(base: Entry?, known: Known?, local: Local?, now: Double): Entry? {
            if (local == null) {
                if (base == null || known == null) return base
                return base.unsavedIf(known.isSaved, now).clearedIf(known.lastRead != null, now)
            }
            val state = local.state
            if (base == null || known == null) {
                val first = Entry(
                    manga = local.manga,
                    isSaved = state.isSaved,
                    readChapters = state.read,
                    pages = state.pages,
                    lastChapter = local.lastChapter,
                    lastRead = state.lastRead,
                    savedChange = local.savedAt.takeIf { state.isSaved },
                    readChanges = local.readAt.filterKeys { it in state.read }.ifEmpty { null },
                )
                return base?.merged(first) ?: first
            }

            val read = state.read - known.read
            val unread = (known.read - state.read).filterTo(mutableSetOf()) { it in local.chapters }
            val changes = base.readChanges.orEmpty() + unread.associateWith { now } + read.associateWith { chapter ->
                local.readAt[chapter]?.takeIf { it > (base.readChanges?.get(chapter) ?: NEVER) } ?: now
            }
            val pages = base.pages - (known.pages.keys - state.pages.keys).filter { it in local.chapters }.toSet() -
                read + state.pages.filter { (chapter, page) -> known.pages[chapter] != page }
            val isNewer = state.lastRead.isAfter(known.lastRead) && state.lastRead.isAfter(base.lastRead)
            return base.copy(
                readChapters = base.readChapters + read - unread,
                readChanges = changes.ifEmpty { null },
                pages = pages,
                lastRead = if (isNewer) state.lastRead else base.lastRead,
                lastChapter = if (isNewer) local.lastChapter else base.lastChapter,
            )
                .let {
                    if (state.isSaved && !known.isSaved) {
                        val time = local.savedAt?.takeIf { time -> time > (base.savedChange ?: NEVER) } ?: now
                        it.copy(isSaved = true, savedChange = time)
                    } else {
                        it.unsavedIf(known.isSaved && !state.isSaved, now)
                    }
                }
                .clearedIf(known.lastRead != null && state.lastRead == null, now)
        }

        /** What [entry] asks of this phone, which has [state] and these [chapters]. */
        fun changes(entry: Entry, state: Known, chapters: Set<String>): Changes {
            val lastChapter = entry.lastChapter?.id
            return Changes(
                isSaved = entry.isSaved.takeIf { it != state.isSaved },
                read = entry.readChapters.filterTo(mutableSetOf()) { it in chapters && it !in state.read },
                unread = state.read.filterTo(mutableSetOf()) { it in chapters && it !in entry.readChapters },
                pages = entry.pages.filter { (chapter, page) ->
                    chapter in chapters && chapter !in entry.readChapters && state.pages[chapter] != page
                },
                lastRead = entry.lastRead.takeIf { lastChapter in chapters && it.isAfter(state.lastRead) },
                clearsHistory = entry.lastRead == null && state.lastRead != null,
            )
        }

        /** The state after [changes]. */
        fun after(state: Known, changes: Changes): Known = state.copy(
            isSaved = changes.isSaved ?: state.isSaved,
            read = state.read + changes.read - changes.unread,
            pages = state.pages + changes.pages - changes.read,
            lastRead = when {
                changes.clearsHistory -> null
                // The database keeps thousandths
                changes.lastRead != null -> time(instant(changes.lastRead))
                else -> state.lastRead
            },
        )

        private fun Entry.unsavedIf(condition: Boolean, now: Double) =
            if (condition) copy(isSaved = false, savedChange = now) else this

        private fun Entry.clearedIf(condition: Boolean, now: Double) =
            if (condition) copy(lastRead = null, lastChapter = null, historyCleared = now) else this

        private fun Double?.isAfter(other: Double?): Boolean = this != null && this > (other ?: NEVER) + 0.001
    }
}
