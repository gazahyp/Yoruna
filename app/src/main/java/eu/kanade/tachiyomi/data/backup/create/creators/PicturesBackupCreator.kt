package eu.kanade.tachiyomi.data.backup.create.creators

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.models.BackupPicture
import eu.kanade.tachiyomi.ui.bookmark.PageBookmarkStore
import eu.kanade.tachiyomi.ui.journal.PanelGallery
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import java.io.IOException

/** The pictures that no source has: the gallery, and the small ones of bookmarked pages. */
@Inject
class PicturesBackupCreator(
    private val gallery: PanelGallery,
    private val bookmarks: PageBookmarkStore,
) {
    /** @param limit how many bytes all of them can have. */
    operator fun invoke(limit: Long): Sequence<BackupPicture> {
        return (gallery.stored() + bookmarks.stored()).upTo(limit).mapNotNull {
            try {
                it.read()
            } catch (e: IOException) {
                logcat(LogPriority.WARN, e) { "Could not read a picture for the backup" }
                null
            }
        }
    }

    internal companion object {
        /** Skips a picture that is too large for what is left, a smaller one can still fit. */
        fun List<BackupPicture.Stored>.upTo(limit: Long): Sequence<BackupPicture.Stored> = sequence {
            var left = limit
            this@upTo.forEach {
                val size = it.file.length()
                if (size in 1..left) {
                    left -= size
                    yield(it)
                }
            }
        }
    }
}
