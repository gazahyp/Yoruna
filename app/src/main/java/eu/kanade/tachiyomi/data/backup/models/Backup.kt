package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

@Serializable
data class Backup(
    @ProtoNumber(1) val backupManga: List<BackupManga>,
    @ProtoNumber(2) var backupCategories: List<BackupCategory> = emptyList(),
    // @ProtoNumber(100) var backupBrokenSources, legacy source model with non-compliant proto number,
    @ProtoNumber(101) var backupSources: List<BackupSource> = emptyList(),
    @ProtoNumber(104) var backupPreferences: List<BackupPreference> = emptyList(),
    @ProtoNumber(105) var backupSourcePreferences: List<BackupSourcePreferences> = emptyList(),
    @ProtoNumber(106) var backupExtensionStores: List<BackupExtensionStore> = emptyList(),
    // Yoruna values start here
    @ProtoNumber(200) var backupRemovedTitles: List<BackupRemovedTitle> = emptyList(),
    // @ProtoNumber(201) is every BackupPicture
    @ProtoNumber(202) var backupMarks: List<BackupMark> = emptyList(),
    @ProtoNumber(203) var backupJournals: List<BackupJournal> = emptyList(),
    @ProtoNumber(204) var backupJournalRemovals: List<BackupJournalRemoval> = emptyList(),
)
