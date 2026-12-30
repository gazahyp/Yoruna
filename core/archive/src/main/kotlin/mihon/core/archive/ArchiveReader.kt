package mihon.core.archive

import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import java.io.Closeable
import java.io.IOException
import java.io.InputStream

class ArchiveReader(pfd: ParcelFileDescriptor) : Closeable {
    internal val size = pfd.statSize
    internal val address = Os.mmap(0, size, OsConstants.PROT_READ, OsConstants.MAP_PRIVATE, pfd.fileDescriptor, 0)

    // Whoever reads the memory right now, so that it's only unmapped once nobody does
    private var users = 0
    private var isClosed = false

    // Handle of the Rust ZIP reader, or 0 when libarchive reads this archive
    private val zip = if (NativeZip.isAvailable) NativeZip.open(address, size) else 0L

    /** Whether each file can be read right away, without going through the ones before it. */
    val isQuick: Boolean
        get() = zip != 0L

    fun <T> useEntries(block: (Sequence<ArchiveEntry>) -> T): T {
        zipEntries()?.let { return block(it.asSequence()) }
        return ArchiveInputStream(this).use {
            block(generateSequence { it.getNextEntry() })
        }
    }

    private fun zipEntries(): List<ArchiveEntry>? = whileOpen {
        if (zip == 0L) return@whileOpen null
        NativeZip.names(zip)?.mapIndexed { index, name -> ArchiveEntry(name, NativeZip.isFile(zip, index)) }
    }

    fun getInputStream(entryName: String): InputStream? {
        if (zip != 0L) {
            val stream = whileOpen {
                val index = NativeZip.find(zip, entryName)
                if (index < 0) return null
                NativeZip.openEntry(zip, index)
            }
            if (stream != 0L) return NativeZipInputStream(stream) { read -> whileOpen(read) }
        }

        val archive = ArchiveInputStream(this)
        try {
            while (true) {
                val entry = archive.getNextEntry() ?: break
                if (entry.name == entryName) {
                    return archive
                }
            }
        } catch (e: Exception) {
            archive.close()
            throw e
        }
        archive.close()
        return null
    }

    /** Runs [block] while the memory stays, even when the archive is closed in the meantime. */
    internal inline fun <T> whileOpen(block: () -> T): T {
        enter()
        try {
            return block()
        } finally {
            leave()
        }
    }

    @Synchronized
    internal fun enter() {
        if (isClosed) throw IOException("Archive closed")
        users++
    }

    @Synchronized
    internal fun leave() {
        users--
        if (isClosed && users == 0) free()
    }

    @Synchronized
    override fun close() {
        if (isClosed) return
        isClosed = true
        if (users == 0) free()
    }

    private fun free() {
        if (zip != 0L) NativeZip.close(zip)
        Os.munmap(address, size)
    }
}
