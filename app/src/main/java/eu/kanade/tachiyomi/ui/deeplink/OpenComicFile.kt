package eu.kanade.tachiyomi.ui.deeplink

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.hippo.unifile.UniFile
import dev.icerock.moko.resources.StringResource
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.download.Downloader
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.util.storage.DiskUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.archive.archiveReader
import mihon.core.archive.epubReader
import mihon.core.archive.pdfReader
import mihon.domain.manga.model.toDomainManga
import mihon.domain.source.interactor.UpdateMangaFromRemote
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.interactor.GetChapterByUrlAndMangaId
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.i18n.MR
import tachiyomi.source.local.LocalSource
import tachiyomi.source.local.io.LocalSourceFileSystem
import java.io.IOException

/**
 * Makes a comic file from another app readable. It is copied to the local source, because the other app only lends it
 * for a moment, and because it can be found there again later.
 */
@Inject
class OpenComicFile(
    private val context: Context,
    private val localFiles: LocalSourceFileSystem,
    private val networkToLocalManga: NetworkToLocalManga,
    private val updateMangaFromRemote: UpdateMangaFromRemote,
    private val getChapterByUrlAndMangaId: GetChapterByUrlAndMangaId,
) {

    sealed interface Result {
        data class Ready(val mangaId: Long, val chapterId: Long) : Result
        data class Failed(val reason: StringResource) : Result
    }

    suspend operator fun invoke(uri: Uri): Result = withContext(Dispatchers.IO) {
        try {
            val (displayName, size) = describe(uri)
            val name = ComicFileName.of(displayName, context.contentResolver.getType(uri))
                ?: return@withContext Result.Failed(MR.strings.open_comic_unsupported)
            val base = localFiles.getBaseDirectory()
                ?: return@withContext Result.Failed(MR.strings.open_comic_no_storage)

            val folderName = DiskUtil.buildValidFilename(name.comic, MAX_NAME_BYTES)
            val isNewFolder = base.findFile(folderName) == null
            val folder = base.createDirectory(folderName) ?: throw IOException("Can't create a folder")
            val file = try {
                findOrCopy(uri, size, name, folder)
            } finally {
                if (isNewFolder && folder.listFiles().isNullOrEmpty()) folder.delete()
            }
            if (file == null) return@withContext Result.Failed(MR.strings.open_comic_no_pages)
            register(name.comic, folder.name ?: folderName, file)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed to open a comic file" }
            Result.Failed(MR.strings.open_comic_failed)
        }
    }

    /** The name and the size of the file. */
    private fun describe(uri: Uri): Pair<String, Long?> {
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val (name, size) = context.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
            Pair(
                if (nameColumn >= 0) cursor.getString(nameColumn) else null,
                if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) cursor.getLong(sizeColumn) else null,
            )
        } ?: Pair(null, null)
        return Pair(name ?: uri.lastPathSegment.orEmpty().substringAfterLast('/'), size)
    }

    /** Opening the same file again doesn't copy it again. Null if there are no pages in it. */
    private suspend fun findOrCopy(uri: Uri, size: Long?, name: ComicFileName, folder: UniFile): String? {
        findSame(folder, name, size).file?.let { return it }

        val fileName = name.fileName(1)
        folder.findFile(fileName + Downloader.TMP_DIR_SUFFIX)?.delete()
        val part = folder.createFile(fileName + Downloader.TMP_DIR_SUFFIX) ?: throw IOException("Can't create a file")
        var isKept = false
        try {
            copy(uri, part)
            if (!hasPages(part, name.extension)) return null
            // Not every app tells the size beforehand
            val same = findSame(folder, name, part.length())
            same.file?.let { return it }
            if (!part.renameTo(same.freeName)) throw IOException("Can't rename the file")
            isKept = true
            return part.name ?: same.freeName
        } finally {
            if (!isKept) part.delete()
        }
    }

    /** Looks for the file under its own name, and as "Name (2)" and so on if another file already has that. */
    private fun findSame(folder: UniFile, name: ComicFileName, size: Long?): Place {
        var number = 1
        while (true) {
            val fileName = name.fileName(number)
            val file = folder.findFile(fileName) ?: return Place(file = null, freeName = fileName)
            if (file.length() == size) return Place(file = fileName, freeName = fileName)
            number++
        }
    }

    private class Place(val file: String?, val freeName: String)

    private fun ComicFileName.fileName(number: Int): String {
        val ending = if (number == 1) "" else " ($number)"
        return DiskUtil.buildValidFilename(chapter, MAX_NAME_BYTES) + ending + "." + extension
    }

    private suspend fun copy(uri: Uri, target: UniFile) {
        val source = context.contentResolver.openInputStream(uri) ?: throw IOException("Can't read the file")
        source.use { input ->
            target.openOutputStream().use { output ->
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
            }
        }
    }

    /** Other things are kept in ZIP files too. */
    private fun hasPages(file: UniFile, extension: String): Boolean = when (extension) {
        "pdf" -> file.pdfReader(context).use { it.pageCount > 0 }
        "epub" -> file.epubReader(context).use { it.getImagesFromPages().isNotEmpty() }
        else -> file.archiveReader(context).use { reader ->
            reader.useEntries { entries ->
                entries.any { it.isFile && ImageUtil.isImage(it.name) { reader.getInputStream(it.name)!! } }
            }
        }
    }

    private suspend fun register(title: String, folderName: String, fileName: String): Result {
        val comic = SManga.create().also {
            it.url = folderName
            it.title = title
        }
        val manga = networkToLocalManga(comic.toDomainManga(LocalSource.ID))
        updateMangaFromRemote(manga, fetchDetails = true, fetchChapters = true).getOrThrow()
        val chapter = getChapterByUrlAndMangaId.await("$folderName/$fileName", manga.id)
            ?: throw IOException("The chapter is missing")
        return Result.Ready(mangaId = manga.id, chapterId = chapter.id)
    }
}

/** Leaves room for what is added to the names. */
private const val MAX_NAME_BYTES = 200
private const val BUFFER_BYTES = 64 * 1024
