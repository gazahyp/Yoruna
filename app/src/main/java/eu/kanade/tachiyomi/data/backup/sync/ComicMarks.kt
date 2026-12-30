package eu.kanade.tachiyomi.data.backup.sync

import dev.zacsweers.metro.Inject
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.data.backup.models.BackupMark
import eu.kanade.tachiyomi.ui.journal.ReadingStatus
import eu.kanade.tachiyomi.ui.journal.ReadingStatuses
import eu.kanade.tachiyomi.ui.social.MyReviews
import tachiyomi.core.common.preference.getAndSet

/** What the user chose for their comics on this phone: the status, the review, and which ones are secret. */
@Inject
class ComicMarks(
    private val statuses: ReadingStatuses,
    private val reviews: MyReviews,
    private val preferences: UiPreferences,
) {
    fun get(): Map<Pair<String, String>, String> = buildMap {
        statuses.get().forEach { (key, status) -> put(STATUS to key, status.name) }
        reviews.all.get().forEach { (key, review) -> put(REVIEW to key, MyReviews.toText(review)) }
        preferences.secretManga.get().forEach { put(SECRET to it, "1") }
    }

    /**
     * Takes over what another phone changed.
     *
     * @param before what was here when the sync began. A comic that the user changed since then stays as it is.
     */
    fun set(marks: SyncedMarks, before: Map<Pair<String, String>, String>) {
        val now = get()
        val changes = marks.toList().filter { it.value != now[it.id].orEmpty() && now[it.id] == before[it.id] }
            .groupBy({ it.kind }, { it.key to it.value })
        changes[STATUS]?.let { found ->
            // A newer version of the app can have a status that this one doesn't know
            val known = found.map { (key, name) -> key to ReadingStatus.entries.find { it.name == name } to name }
                .filter { (change, name) -> change.second != null || name.isEmpty() }
            statuses.set(known.associate { it.first })
        }
        changes[REVIEW]?.let { found ->
            val known = found.map { (key, text) -> key to MyReviews.fromText(text) to text }
                .filter { (change, text) -> change.second != null || text.isEmpty() }
            reviews.set(known.associate { it.first })
        }
        changes[SECRET]?.let { found ->
            val (gone, secret) = found.partition { (_, value) -> value.isEmpty() }
            preferences.secretManga.getAndSet { keys ->
                keys - gone.map { it.first }.toSet() + secret.map { it.first }
            }
        }
    }

    private companion object {
        const val STATUS = "status"
        const val REVIEW = "review"
        const val SECRET = "secret"
    }
}

/** What the user chose on any of their phones, and when. The newest choice counts. */
class SyncedMarks(marks: List<BackupMark>) {

    private val byId = marks.groupBy { it.id }.mapValues { (_, copies) -> copies.maxWith(NEWEST) }

    fun toList(): List<BackupMark> = byId.values.toList()

    operator fun plus(other: List<BackupMark>) = SyncedMarks(toList() + other)

    /** Everything until [now], when the phone has [marks]. These are the ones after the last sync. */
    fun changedUntil(now: Long, marks: Map<Pair<String, String>, String>): SyncedMarks {
        // Everything gone at once is more likely a problem than a wish
        if (marks.isEmpty() && byId.values.count { it.value.isNotEmpty() } > FEW) return this
        return SyncedMarks(
            (byId.keys + marks.keys).mapNotNull { id ->
                val value = marks[id].orEmpty()
                val known = byId[id]
                if (known?.value.orEmpty() == value) known else BackupMark(id.first, id.second, value, now)
            },
        )
    }

    /** Leaves out what was taken back so long ago that every phone should know. */
    fun cleaned(now: Long) = SyncedMarks(toList().filter { it.value.isNotEmpty() || it.time > now - KEPT })

    private companion object {
        const val FEW = 5
        const val KEPT = 365L * 24 * 60 * 60 * 1000

        // Two phones that changed something at the same time have to come to the same end
        val NEWEST = compareBy<BackupMark>({ it.time }, { it.value })
    }
}
