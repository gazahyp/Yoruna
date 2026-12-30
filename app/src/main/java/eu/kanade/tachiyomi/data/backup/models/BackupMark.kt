package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * Something that the user chose for a comic, such as its status, for their other phones.
 *
 * @param value empty when the user took it back.
 * @param time when it changed.
 */
@Serializable
data class BackupMark(
    @ProtoNumber(1) val kind: String = "",
    @ProtoNumber(2) val key: String = "",
    @ProtoNumber(3) val value: String = "",
    @ProtoNumber(4) val time: Long = 0,
) {
    val id: Pair<String, String> get() = kind to key
}
