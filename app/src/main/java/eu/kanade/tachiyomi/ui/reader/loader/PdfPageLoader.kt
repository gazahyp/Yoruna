package eu.kanade.tachiyomi.ui.reader.loader

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import mihon.core.archive.PdfReader
import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlin.time.Duration.Companion.days

/**
 * Loader used to load a chapter from a .pdf file. A page is only drawn when it is needed, and then kept in a file
 * because the reader opens it more than once.
 */
internal class PdfPageLoader(
    private val reader: PdfReader,
    private val scope: CoroutineScope,
    cacheDir: File,
) : PageLoader() {

    override var isLocal: Boolean = true

    private val folder = newFolder(cacheDir)

    override suspend fun getPages(): List<ReaderPage> {
        return List(reader.pageCount) { i ->
            ReaderPage(i).apply {
                stream = { open(i) }
                status = Page.State.Ready
            }
        }
    }

    override suspend fun loadPage(page: ReaderPage) {
        check(!isRecycled)
    }

    @Synchronized
    private fun open(index: Int): InputStream {
        check(!isRecycled)
        val file = File(folder, "$index.jpg")
        if (!file.exists()) {
            folder.mkdirs()
            val part = File(folder, "$index.part")
            part.outputStream().buffered().use { reader.writePage(index, it) }
            check(part.renameTo(file))
        }
        return file.inputStream()
    }

    override fun recycle() {
        super.recycle()
        // Not right here, because a page may still be in the works
        scope.launch(Dispatchers.IO) { cleanUp() }
    }

    @Synchronized
    private fun cleanUp() {
        reader.close()
        folder.deleteRecursively()
    }

    private companion object {
        /** Also removes what is left of readers that were closed by the system. */
        fun newFolder(cacheDir: File): File {
            val parent = File(cacheDir, "pdf_pages")
            val old = System.currentTimeMillis() - 1.days.inWholeMilliseconds
            parent.listFiles().orEmpty().filter { it.lastModified() < old }.forEach { it.deleteRecursively() }
            return File(parent, UUID.randomUUID().toString())
        }
    }
}
