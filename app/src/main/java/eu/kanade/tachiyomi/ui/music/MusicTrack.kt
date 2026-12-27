package eu.kanade.tachiyomi.ui.music

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** What plays now. Times are in seconds. */
@Serializable
data class MusicTrack(
    val title: String,
    val artist: String = "",
    val artwork: String? = null,
    val isPlaying: Boolean = false,
    val position: Double = 0.0,
    val duration: Double = 0.0,
) {
    val progress: Float
        get() = if (duration > 0) (position / duration).toFloat().coerceIn(0f, 1f) else 0f

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** Null when nothing plays, or when the page answers with something else. */
        fun parse(text: String?): MusicTrack? {
            if (text == null || text == "null") return null
            return try {
                json.decodeFromString<MusicTrack>(text).takeIf { it.title.isNotBlank() }
            } catch (_: SerializationException) {
                null
            }
        }
    }
}
