package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import java.io.File

/**
 * A picture that only this phone has. It is field 201 of a [Backup], but not declared there: a gallery can be big, so
 * the pictures are written and read one at a time.
 *
 * @param info says what the picture belongs to, depending on [kind].
 */
@Serializable
class BackupPicture(
    @ProtoNumber(1) val kind: Int = 0,
    @ProtoNumber(2) val info: String = "",
    @ProtoNumber(3) val bytes: ByteArray = ByteArray(0),
) {
    /** A picture before it is read. */
    class Stored(val file: File, val kind: Int, val info: String) {
        fun read() = BackupPicture(kind, info, file.readBytes())
    }

    companion object {
        const val PANEL = 1
        const val BOOKMARK = 2
    }
}
