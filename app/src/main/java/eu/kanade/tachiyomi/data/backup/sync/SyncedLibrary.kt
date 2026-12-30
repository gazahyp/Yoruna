package eu.kanade.tachiyomi.data.backup.sync

import android.content.Context
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupMark
import eu.kanade.tachiyomi.data.backup.models.BackupRemovedTitle
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.model.Manga
import java.io.File
import java.io.IOException

/**
 * What the library looked like after the last sync, and what was removed from it. A title that is gone since then was
 * removed on this phone, however that happened. The same goes for what the user chose for the titles, the [marks].
 */
@Serializable
data class SyncedLibrary(
    @ProtoNumber(1) val titles: List<BackupRemovedTitle> = emptyList(),
    @ProtoNumber(2) val removed: List<BackupRemovedTitle> = emptyList(),
    @ProtoNumber(3) val marks: List<BackupMark> = emptyList(),
) {

    /** Everything removed until [now], when the library has [favorites] left. */
    fun removedUntil(now: Long, favorites: List<Manga>): RemovedTitles {
        val known = RemovedTitles(removed)
        // A whole library that is gone is more likely a problem than a wish
        if (favorites.isEmpty() && titles.size > SMALL_LIBRARY) return known
        val left = favorites.mapTo(HashSet()) { it.source to it.url }
        return known + titles.filter { (it.source to it.url) !in left }.map { it.copy(removedAt = now) }
    }

    fun save(context: Context) {
        file(context).writeBytes(ProtoBuf.encodeToByteArray(serializer(), this))
    }

    companion object {
        private const val SMALL_LIBRARY = 5

        // Left out of device transfers: next to an empty library it would remove everything everywhere
        private fun file(context: Context) = File(context.noBackupFilesDir, "synced_library")

        fun load(context: Context): SyncedLibrary = try {
            file(context).takeIf { it.exists() }?.let { ProtoBuf.decodeFromByteArray(serializer(), it.readBytes()) }
        } catch (e: IOException) {
            logcat(LogPriority.WARN, e)
            null
        } catch (e: SerializationException) {
            logcat(LogPriority.WARN, e)
            null
        } ?: SyncedLibrary()

        fun forget(context: Context) {
            file(context).delete()
        }

        fun of(favorites: List<Manga>, removed: RemovedTitles, marks: SyncedMarks) = SyncedLibrary(
            titles = favorites.map { BackupRemovedTitle(it.source, it.url) },
            removed = removed.toList(),
            marks = marks.toList(),
        )
    }
}

/** The last time that each title was removed. */
class RemovedTitles(titles: List<BackupRemovedTitle>) {

    private val removedAt = titles
        .groupBy { it.source to it.url }
        .mapValues { (_, copies) -> copies.maxOf { it.removedAt } }

    operator fun plus(other: List<BackupRemovedTitle>) = RemovedTitles(toList() + other)

    fun toList() = removedAt.map { (title, time) -> BackupRemovedTitle(title.first, title.second, time) }

    /** Whether [manga] was removed after it came into the library. */
    fun includes(manga: Manga): Boolean {
        return includes(manga.source, manga.url, manga.favoriteAt?.toEpochMilliseconds() ?: return false)
    }

    fun includes(manga: BackupManga): Boolean {
        val addedAt = manga.dateAdded.takeIf { it > 0 } ?: ((manga.favoriteModifiedAt ?: 0) * 1000)
        return manga.favorite && includes(manga.source, manga.url, addedAt)
    }

    private fun includes(source: Long, url: String, addedAt: Long): Boolean {
        return addedAt <= (removedAt[source to url] ?: return false)
    }

    /** Leaves out what is in the library again and what every phone should know by now. */
    fun cleaned(now: Long, favorites: List<Manga>): RemovedTitles {
        val back = favorites.mapTo(HashSet()) { it.source to it.url }
        return RemovedTitles(toList().filter { (it.source to it.url) !in back && it.removedAt > now - KEPT })
    }

    private companion object {
        const val KEPT = 365L * 24 * 60 * 60 * 1000
    }
}
