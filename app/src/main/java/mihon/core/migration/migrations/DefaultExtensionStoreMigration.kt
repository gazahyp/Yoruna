package mihon.core.migration.migrations

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import eu.kanade.domain.source.service.SourcePreferences
import mihon.core.migration.Migration
import mihon.core.migration.MigrationContext
import mihon.domain.extension.model.ExtensionStore
import mihon.domain.extension.repository.ExtensionStoreRepository

/** Adds the extension store that comes with the app, once. A user who removes it won't get it back. */
@Inject
@ContributesIntoSet(AppScope::class)
class DefaultExtensionStoreMigration(
    private val sourcePreferences: SourcePreferences,
    private val repository: ExtensionStoreRepository,
) : Migration {
    override val version: Float = Migration.ALWAYS

    override suspend fun invoke(migrationContext: MigrationContext): Boolean {
        val isAdded = sourcePreferences.defaultExtensionStoreAdded
        if (isAdded.get()) return true
        if (repository.getAll().none { it.signingKey == DEFAULT_STORE.signingKey }) repository.upsert(DEFAULT_STORE)
        isAdded.set(true)
        return true
    }

    private companion object {
        val DEFAULT_STORE = ExtensionStore(
            indexUrl = "https://raw.githubusercontent.com/keiyoushi/extensions/repo/index.pb",
            name = "Keiyoushi",
            badgeLabel = "KEI",
            signingKey = "9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2",
            contact = ExtensionStore.Contact(
                website = "https://keiyoushi.github.io",
                discord = "https://discord.gg/3FbCpdKbdY",
            ),
            isLegacy = false,
            extensionListUrl = null,
        )
    }
}
