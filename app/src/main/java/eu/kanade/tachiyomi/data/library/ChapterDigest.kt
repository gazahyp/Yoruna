package eu.kanade.tachiyomi.data.library

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.library.model.LibraryManga
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Collects the new chapters of a day, to tell the user about them only once. */
@Inject
@SingleIn(AppScope::class)
class ChapterDigest(
    private val context: Context,
    private val uiPreferences: UiPreferences,
    preferenceStore: PreferenceStore,
) {

    /** The number of new chapters by the id of the entry. */
    private val waiting: Preference<Map<Long, Int>> = preferenceStore.getObjectFromString(
        key = Preference.appStateKey("chapter_digest"),
        defaultValue = emptyMap(),
        serializer = { Json.encodeToString(serializer, it) },
        deserializer = { Json.decodeFromString(serializer, it) },
    )

    /** @return false when the user wants to know about them right away. */
    @Synchronized
    fun collect(found: Map<Long, Int>): Boolean {
        if (!uiPreferences.chapterDigest.get()) return false
        waiting.set(waiting.get().plusCounts(found))
        schedule(ExistingWorkPolicy.KEEP)
        return true
    }

    @Synchronized
    fun take(): Map<Long, Int> = waiting.get().also { waiting.delete() }

    /** After the user changed the settings. What was collected comes right away when it was turned off. */
    fun onSettingsChanged(isOn: Boolean, hour: Int) {
        if (waiting.get().isNotEmpty()) {
            schedule(ExistingWorkPolicy.REPLACE, if (isOn) untilHour(hour) else Duration.ZERO)
        }
    }

    private fun schedule(
        policy: ExistingWorkPolicy,
        delay: Duration = untilHour(
            uiPreferences.chapterDigestHour.get(),
        ),
    ) {
        val request = OneTimeWorkRequestBuilder<ChapterDigestWorker>()
            .setInitialDelay(delay.toMinutes(), TimeUnit.MINUTES)
            .build()
        context.workManager.enqueueUniqueWork("ChapterDigest", policy, request)
    }

    companion object {
        private val serializer = MapSerializer(Long.serializer(), Int.serializer())

        internal fun Map<Long, Int>.plusCounts(found: Map<Long, Int>): Map<Long, Int> {
            return (keys + found.keys).associateWith { (this[it] ?: 0) + (found[it] ?: 0) }
        }

        /** The time until the clock shows [hour] again. */
        internal fun untilHour(hour: Int, now: LocalDateTime = LocalDateTime.now()): Duration {
            val today = now.toLocalDate().atTime(hour, 0)
            return Duration.between(now, if (today > now) today else today.plusDays(1))
        }

        /** Without what was read or removed in the meantime. The entries with the most new chapters are first. */
        internal fun stillNew(counts: Map<Long, Int>, library: List<LibraryManga>): List<Pair<LibraryManga, Int>> {
            return library.distinctBy { it.id }
                .map { it to minOf(counts[it.id] ?: 0, it.unreadCount.toInt()) }
                .filter { it.second > 0 }
                .sortedByDescending { it.second }
        }
    }
}
