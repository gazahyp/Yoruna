package eu.kanade.tachiyomi.ui.reader.model

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.translate.PageTexts
import java.io.InputStream

open class ReaderPage(
    index: Int,
    url: String = "",
    imageUrl: String? = null,
    var stream: (() -> InputStream)? = null,
) : Page(index, url, imageUrl, null) {

    open lateinit var chapter: ReaderChapter

    /** The texts of the translation that is shown, or null when the page is shown as it is. */
    @Volatile
    var translation: PageTexts? = null

    /** Whether the viewers leave this page out, because it isn't part of the comic. */
    @Volatile
    var isHidden = false

    /** Tells the picture of this page from others, once it was looked at. */
    @Volatile
    var picture: String? = null
}
