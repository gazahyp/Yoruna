package eu.kanade.tachiyomi.ui.music

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlin.math.abs

/** Looks lyrics up at LRCLIB, a free and open collection. It learns the title and the artist, nothing else. */
@Inject
class LyricsSource(private val network: NetworkHelper) {

    suspend fun find(track: MusicTrack): Lyrics? = withContext(Dispatchers.IO) {
        val title = cleanTitle(track.title)
        val artist = mainArtist(track.artist)
        val byName = SEARCH.newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .build()
        best(search(byName), track.duration)
            ?: best(search(SEARCH.newBuilder().addQueryParameter("q", "$title $artist".trim()).build()), track.duration)
    }

    private suspend fun search(url: HttpUrl): List<Answer> {
        return network.client.newCall(GET(url)).awaitSuccess().use { json.decodeFromString(it.body.string()) }
    }

    @Serializable
    internal data class Answer(
        val duration: Double? = null,
        val plainLyrics: String? = null,
        val syncedLyrics: String? = null,
    )

    internal companion object {
        private val SEARCH = "https://lrclib.net/api/search".toHttpUrl()
        private val json = Json { ignoreUnknownKeys = true }

        /** Another recording of the song has its words at other times. */
        private const val SAME_RECORDING_SECONDS = 4.0

        private val EXTRA = (
            """\s*[(\[][^)\]]*\b(official|video|audio|lyrics?|lirik|visuali[sz]er|remaster(ed)?|mv|m/v|hd|hq|4k|""" +
                """feat\.?|ft\.?|live|performance)\b[^)\]]*[)\]]"""
            ).toRegex(RegexOption.IGNORE_CASE)
        private val NEXT_ARTIST = """\s*(,|&|•|\s(feat\.?|ft\.?|x|dan|and)\s).*""".toRegex(RegexOption.IGNORE_CASE)

        fun cleanTitle(title: String): String = title.replace(EXTRA, "").trim().ifEmpty { title }

        fun mainArtist(artist: String): String {
            return artist.replace(NEXT_ARTIST, "").removeSuffix(" - Topic").trim().ifEmpty { artist }
        }

        fun best(answers: List<Answer>, duration: Double): Lyrics? {
            val nearest = answers.sortedBy { abs((it.duration ?: 0.0) - duration) }
            return nearest
                .filter { duration <= 0 || abs((it.duration ?: 0.0) - duration) <= SAME_RECORDING_SECONDS }
                .firstNotNullOfOrNull { it.syncedLyrics?.let(Lyrics::parseSynced) }
                ?: nearest.firstNotNullOfOrNull { it.plainLyrics?.let(Lyrics::parsePlain) }
        }
    }
}
