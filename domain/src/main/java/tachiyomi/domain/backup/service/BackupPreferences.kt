package tachiyomi.domain.backup.service

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

@Inject
@SingleIn(AppScope::class)
class BackupPreferences(
    preferenceStore: PreferenceStore,
) {

    val backupInterval: Preference<Int> = preferenceStore.getInt("backup_interval", 12)

    val lastAutoBackupTimestamp: Preference<Long> = preferenceStore.getLong(
        Preference.appStateKey("last_auto_backup_timestamp"),
        0L,
    )

    /** The file that the phones of one user share. Empty when they do not sync. */
    val syncFile: Preference<String> = preferenceStore.getString(Preference.appStateKey("sync_file"), "")

    val syncAutomatically: Preference<Boolean> = preferenceStore.getBoolean(
        Preference.appStateKey("sync_automatically"),
        true,
    )

    val lastSyncTimestamp: Preference<Long> = preferenceStore.getLong(
        Preference.appStateKey("last_sync_timestamp"),
        0L,
    )

    val lastSyncFailed: Preference<Boolean> = preferenceStore.getBoolean(
        Preference.appStateKey("last_sync_failed"),
        false,
    )

    /** What this phone wrote last, to see whether another phone changed the file since. */
    val lastSyncWritten: Preference<String> = preferenceStore.getString(Preference.appStateKey("last_sync_written"), "")

    /** Set while this phone writes. When it stays set, the file is damaged and must be written again, not read. */
    val syncWriting: Preference<Boolean> = preferenceStore.getBoolean(Preference.appStateKey("sync_writing"), false)
}
