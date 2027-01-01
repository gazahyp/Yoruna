package eu.kanade.tachiyomi.source.website

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.source.service.SourcePreferences
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getAndSet

/** Keeps the sites the user added. */
@Inject
@SingleIn(AppScope::class)
class WebsiteStore(
    preferenceStore: PreferenceStore,
    private val sourcePreferences: SourcePreferences,
) {
    val websites: Preference<List<Website>> = preferenceStore.getObjectFromString(
        key = "websites",
        defaultValue = emptyList(),
        serializer = { json.encodeToString(serializer, it) },
        deserializer = { json.decodeFromString(serializer, it) },
    )

    fun find(id: Long): Website? = websites.get().find { it.id == id }

    @Synchronized
    fun add(name: String, url: HttpUrl): Website {
        val website = Website.create(name.trim(), url)
        websites.set(websites.get().filterNot { it.id == website.id } + website)
        // Sources of a language that is off stay hidden
        sourcePreferences.enabledLanguages.getAndSet { it + Website.LANG }
        sourcePreferences.disabledSources.getAndSet { it - website.id.toString() }
        return website
    }

    @Synchronized
    fun update(id: Long, name: String, url: HttpUrl) {
        val updated = Website.create(name.trim(), url).copy(id = id)
        websites.set(websites.get().map { if (it.id == id) updated else it })
    }

    @Synchronized
    fun remove(id: Long) {
        websites.set(websites.get().filterNot { it.id == id })
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val serializer = ListSerializer(Website.serializer())
    }
}
