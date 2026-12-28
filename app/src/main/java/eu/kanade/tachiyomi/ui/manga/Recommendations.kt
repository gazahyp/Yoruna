package eu.kanade.tachiyomi.ui.manga

import android.util.LruCache
import com.aallam.similarity.NormalizedLevenshtein
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * What readers of a title recommend, by votes on anilist.co. Only the title is sent there.
 */
@Inject
@SingleIn(AppScope::class)
class Recommendations(private val network: NetworkHelper) {

    private val json = Json { ignoreUnknownKeys = true }
    private val known = LruCache<String, List<Titles>>(100)

    /** What was found for an entry, by its id, so that opening it again does not ask the source again. */
    val similar = LruCache<Long, List<SManga>>(50)

    /** The names of one title, in the order in which they are worth a search. */
    data class Titles(val main: List<String>, val others: List<String> = emptyList()) {
        fun fits(title: String): Boolean = (main + others).any { isSame(it, title) }
    }

    /** @return the most recommended title first, or nothing when the title is not known there. */
    suspend fun find(title: String): List<Titles> {
        val key = normalize(title)
        if (key.isEmpty()) return emptyList()
        known[key]?.let { return it }
        val body = buildJsonObject {
            put("query", QUERY)
            putJsonObject("variables") { put("search", clean(title)) }
        }
        val answer = withTimeout(TIMEOUT) {
            network.client
                .newCall(POST(ADDRESS, body = body.toString().toRequestBody("application/json".toMediaType())))
                .awaitSuccess()
                .use { json.decodeFromString<Answer>(it.body.string()) }
        }
        return choose(answer, title).also { known.put(key, it) }
    }

    @Serializable
    internal data class Answer(val data: Data) {
        @Serializable
        data class Data(val Page: Page)

        @Serializable
        data class Page(val media: List<Media>)

        @Serializable
        data class Media(
            val id: Int,
            val type: String? = null,
            val format: String? = null,
            val isAdult: Boolean? = null,
            val title: Title,
            val synonyms: List<String?>? = null,
            val recommendations: Nodes? = null,
        ) {
            val titles: Titles
                get() = Titles(
                    main = listOfNotNull(title.english, title.romaji).distinctBy(::normalize),
                    others = listOfNotNull(title.native) + synonyms.orEmpty().filterNotNull(),
                )
        }

        @Serializable
        data class Title(val romaji: String? = null, val english: String? = null, val native: String? = null)

        @Serializable
        data class Nodes(val nodes: List<Node?>? = null)

        @Serializable
        data class Node(val rating: Int? = null, val mediaRecommendation: Media? = null)
    }

    companion object {
        private const val ADDRESS = "https://graphql.anilist.co"
        private const val TIMEOUT = 10_000L
        private const val SAME = 0.9

        private const val NAMES = "id type format isAdult title { romaji english native } synonyms"
        private const val QUERY =
            "query (\$search: String) { Page(perPage: 8) { media(search: \$search, type: MANGA) { $NAMES " +
                "recommendations(sort: RATING_DESC, perPage: 20) { nodes { rating mediaRecommendation { $NAMES } } } " +
                "} } }"

        private val levenshtein = NormalizedLevenshtein()

        /** Words that sites put around a title. */
        private val extras = Regex(
            """\b(bahasa indonesia|sub(title)? indo(nesia)?|indo(nesia)?|komik|manga|manhwa|manhua|webtoon)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val brackets = Regex("""\([^)]*\)|\[[^]]*]""")

        /** "Komik Solo Leveling (Manhwa) Bahasa Indonesia" is "Solo Leveling". */
        fun clean(title: String): String {
            val rest = title.replace(
                brackets,
                " ",
            ).replace(extras, " ").replace(Regex("""\s+"""), " ").trim(' ', '-', ':')
            // Some titles are nothing but such words
            return rest.ifEmpty { title.trim() }
        }

        fun normalize(title: String): String = clean(title).lowercase().filter { it.isLetterOrDigit() }

        /** Allows a small difference in spelling, but not "2" for "3". */
        fun isSame(one: String, other: String): Boolean {
            val a = normalize(one)
            val b = normalize(other)
            if (a.isEmpty() || b.isEmpty()) return false
            if (a == b) return true
            return a.filter { it.isDigit() } == b.filter { it.isDigit() } && levenshtein.similarity(a, b) >= SAME
        }

        internal fun choose(answer: Answer, title: String): List<Titles> {
            // The search also finds novels and titles that only look alike
            val media = answer.data.Page.media
                .filter { it.titles.fits(title) }
                .maxByOrNull { media -> media.votes.size + if (media.format == "NOVEL") 0 else 100 }
                ?: return emptyList()
            return media.votes
                .filter { it.type == "MANGA" && it.format != "NOVEL" }
                .filter { media.isAdult == true || it.isAdult != true }
                .map { it.titles }
                .filter { it.main.isNotEmpty() }
        }

        private val Answer.Media.votes: List<Answer.Media>
            get() = recommendations?.nodes.orEmpty()
                .filterNotNull()
                .filter { (it.rating ?: 0) > 0 }
                .sortedByDescending { it.rating }
                .mapNotNull { it.mediaRecommendation }
    }
}
