package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/** What was read on one [phone]. Only that phone adds to it, so nothing counts twice when phones sync. */
@Serializable
data class BackupJournal(
    @ProtoNumber(1) val phone: String = "",
    @ProtoNumber(2) val entries: List<BackupJournalEntry> = emptyList(),
)

/**
 * What was read of one comic on one day.
 *
 * @param day counted from 1970.
 * @param time when it changed last, or 0 when it was taken from the history.
 */
@Serializable
data class BackupJournalEntry(
    @ProtoNumber(1) val day: Long = 0,
    @ProtoNumber(2) val source: Long = 0,
    @ProtoNumber(3) val url: String = "",
    @ProtoNumber(4) val title: String = "",
    @ProtoNumber(5) val millis: Long = 0,
    @ProtoNumber(6) val chapters: Int = 0,
    @ProtoNumber(7) val time: Long = 0,
)

/** The user removed a comic from the history at that [time], or all of them. */
@Serializable
data class BackupJournalRemoval(
    @ProtoNumber(1) val key: String = "",
    @ProtoNumber(2) val time: Long = 0,
)
