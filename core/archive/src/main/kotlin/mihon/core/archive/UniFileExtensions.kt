package mihon.core.archive

import android.content.Context
import android.os.ParcelFileDescriptor
import com.hippo.unifile.UniFile

internal fun UniFile.openFileDescriptor(context: Context, mode: String): ParcelFileDescriptor =
    context.contentResolver.openFileDescriptor(uri, mode) ?: error("Failed to open file descriptor: ${filePath ?: uri}")

fun UniFile.archiveReader(context: Context) = openFileDescriptor(context, "r").use { ArchiveReader(it) }

fun UniFile.epubReader(context: Context) = EpubReader(archiveReader(context))

fun UniFile.pdfReader(context: Context): PdfReader {
    // The reader keeps the file open until it is closed itself
    val descriptor = openFileDescriptor(context, "r")
    return try {
        PdfReader(descriptor)
    } catch (e: Exception) {
        descriptor.close()
        throw e
    }
}
