package mihon.core.archive

import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import me.zhanghai.android.libarchive.ArchiveException
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

class ArchiveReader(pfd: ParcelFileDescriptor) : Closeable {
    private val size = pfd.statSize
    private val address = Os.mmap(0, size, OsConstants.PROT_READ, OsConstants.MAP_PRIVATE, pfd.fileDescriptor, 0)

    // Readers hold the read lock, so the memory cannot be unmapped while Rust reads it
    private val lock = ReentrantReadWriteLock()
    private var isClosed = false

    // Handle of the Rust ZIP reader, or 0 when libarchive reads this archive
    private val zip = if (NativeZip.isAvailable) NativeZip.open(address, size) else 0L

    fun <T> useEntries(block: (Sequence<ArchiveEntry>) -> T): T {
        zipEntries()?.let { return block(it.asSequence()) }
        return ArchiveInputStream(address, size).use {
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

        val archive = ArchiveInputStream(address, size)
        try {
            while (true) {
                val entry = archive.getNextEntry() ?: break
                if (entry.name == entryName) {
                    return archive
                }
            }
        } catch (e: ArchiveException) {
            archive.close()
            throw e
        }
        archive.close()
        return null
    }

    private inline fun <T> whileOpen(block: () -> T): T = lock.read {
        if (isClosed) throw IOException("Archive closed")
        block()
    }

    override fun close() {
        lock.write {
            if (isClosed) return
            isClosed = true
            if (zip != 0L) NativeZip.close(zip)
            Os.munmap(address, size)
        }
    }
}
