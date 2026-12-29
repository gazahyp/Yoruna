package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/** A title that was removed from the library, so that the other phones remove it too when they sync. */
@Serializable
data class BackupRemovedTitle(
    @ProtoNumber(1) val source: Long,
    @ProtoNumber(2) val url: String,
    @ProtoNumber(3) val removedAt: Long = 0,
)
