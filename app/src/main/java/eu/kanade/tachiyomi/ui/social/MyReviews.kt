package eu.kanade.tachiyomi.ui.social

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.ui.manga.Recommendations
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

/** @param rating from 1 to 5. */
@Serializable
data class MyReview(val title: String, val rating: Int, val text: String = "", val time: Long = 0) {
    val stars: String
        get() = "\u2605".repeat(rating.coerceIn(0, MAX_RATING)) +
            "\u2606".repeat(MAX_RATING - rating.coerceIn(0, MAX_RATING))

    companion object {
        const val MAX_RATING = 5
        const val MAX_LETTERS = 2000
    }
}

/** What the user thinks of comics. It needs no account, stays on the phone and is part of a backup. */
@Inject
@SingleIn(AppScope::class)
class MyReviews(preferenceStore: PreferenceStore) {

    /** By [key]. */
    val all: Preference<Map<String, MyReview>> = preferenceStore.getObjectFromString(
        key = "my_reviews",
        defaultValue = emptyMap(),
        serializer = { json.encodeToString(serializer, it) },
        deserializer = { json.decodeFromString(serializer, it) },
    )

    @Synchronized
    fun save(review: MyReview) = all.set(all.get() + (key(review.title) to review))

    @Synchronized
    fun remove(title: String) = all.set(all.get() - key(title))

    /** @param changes by [key], null for a review that is gone. */
    @Synchronized
    fun set(changes: Map<String, MyReview?>) {
        val gone = changes.filterValues { it == null }.keys
        all.set(all.get() - gone + changes.mapNotNull { (key, review) -> review?.let { key to it } })
    }

    companion object {
        fun toText(review: MyReview): String = json.encodeToString(MyReview.serializer(), review)

        /** Null when a newer version of the app wrote something else. */
        fun fromText(text: String): MyReview? = try {
            json.decodeFromString(MyReview.serializer(), text)
        } catch (_: SerializationException) {
            null
        }

        private val json = Json { ignoreUnknownKeys = true }
        private val serializer = MapSerializer(String.serializer(), MyReview.serializer())

        /** The same for a comic from every source. */
        fun key(title: String): String = Recommendations.normalize(title).ifEmpty { title.trim().lowercase() }
    }
}
