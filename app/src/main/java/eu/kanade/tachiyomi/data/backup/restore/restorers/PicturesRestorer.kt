package eu.kanade.tachiyomi.data.backup.restore.restorers

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.models.BackupPicture
import eu.kanade.tachiyomi.ui.bookmark.PageBookmarkStore
import eu.kanade.tachiyomi.ui.journal.PanelGallery

@Inject
class PicturesRestorer(
    private val gallery: PanelGallery,
    private val bookmarks: PageBookmarkStore,
) {
    operator fun invoke(picture: BackupPicture) {
        when (picture.kind) {
            BackupPicture.PANEL -> gallery.restore(picture)
            BackupPicture.BOOKMARK -> bookmarks.restore(picture)
        }
    }
}
