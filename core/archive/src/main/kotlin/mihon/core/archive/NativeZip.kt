package mihon.core.archive

import java.io.IOException
import java.io.InputStream

/**
 * ZIP/CBZ reader written in Rust (see `rust/src/zip.rs`).
 *
 * The functions work on memory that the caller mapped. Every handle must be closed before that memory is unmapped.
 */
internal object NativeZip {

    /** False when the library is missing for this processor. Archives are then read with libarchive only. */
    val isAvailable: Boolean = runCatching { System.loadLibrary("kacacore") }.isSuccess

    /** Returns 0 when the archive is not a plain ZIP and libarchive must read it. */
    @JvmStatic
    external fun open(address: Long, size: Long): Long

    @JvmStatic
    external fun close(archive: Long)

    @JvmStatic
    external fun names(archive: Long): Array<String>?

    @JvmStatic
    external fun isFile(archive: Long, index: Int): Boolean

    /** Returns -1 when the archive has no entry with this name. */
    @JvmStatic
    external fun find(archive: Long, name: String): Int

    /** Returns 0 when the entry uses a compression that libarchive must read. */
    @JvmStatic
    external fun openEntry(archive: Long, index: Int): Long

    /** Returns the number of bytes read, -1 at the end and -2 when the data is damaged. */
    @JvmStatic
    external fun readEntry(stream: Long, target: ByteArray, offset: Int, length: Int): Int

    @JvmStatic
    external fun closeEntry(stream: Long)
}

/**
 * One entry of a [NativeZip]. [whileOpen] runs its block only while the archive memory is still mapped.
 */
internal class NativeZipInputStream(
    private var stream: Long,
    private val whileOpen: (() -> Int) -> Int,
) : InputStream() {

    private val oneByte = ByteArray(1)

    @Synchronized
    override fun read(): Int = if (read(oneByte, 0, 1) == 1) oneByte[0].toInt() and 0xFF else -1

    @Synchronized
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (off < 0 || len < 0 || len > b.size - off) throw IndexOutOfBoundsException()
        if (stream == 0L) throw IOException("Stream closed")
        if (len == 0) return 0
        val count = whileOpen { NativeZip.readEntry(stream, b, off, len) }
        if (count < -1) throw IOException("Damaged archive entry")
        return count
    }

    @Synchronized
    override fun close() {
        if (stream == 0L) return
        NativeZip.closeEntry(stream)
        stream = 0L
    }
}
