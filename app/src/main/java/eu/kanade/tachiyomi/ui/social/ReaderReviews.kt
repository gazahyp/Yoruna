package eu.kanade.tachiyomi.ui.social

import android.util.LruCache
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.ui.manga.Recommendations
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import logcat.LogPriority
import okhttp3.CookieJar
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.parser.Parser
import tachiyomi.core.common.util.system.logcat

/**
 * What readers think of a title, from the public pages of mangaupdates.com and from [AnilistSocial]. Only the title is
 * sent, without an account or cookies.
 */
@Inject
@SingleIn(AppScope::class)
class ReaderReviews(
    network: NetworkHelper,
    private val anilist: AnilistSocial,
) {
    private val client by lazy { network.client.newBuilder().cookieJar(CookieJar.NO_COOKIES).build() }
    private val known = LruCache<String, Found>(50)

    /** @param isPartly whether one of the sites gave no answer. */
    data class Found(
        val opinions: AnilistSocial.Opinions?,
        val series: Series?,
        val comments: Comments,
        val isPartly: Boolean,
    )

    data class Comments(val total: Int = 0, val items: List<Comment> = emptyList())

    /** @param score from 0 to 10. */
    data class Comment(
        val id: Long,
        val title: String,
        val text: String,
        val name: String?,
        val score: Double?,
        val time: Long?,
    )

    suspend fun load(title: String): Found {
        val key = Recommendations.normalize(title)
        known[key]?.let { return it }
        return coroutineScope {
            val opinions = async { attempt { anilist.opinions(title) } }
            val readers = async {
                attempt {
                    // Another name of the comic helps when the one of the source is not known there
                    val series = find(title)
                        ?: opinions.await().getOrNull()?.media?.let { media ->
                            listOfNotNull(media.title.romaji, media.title.english)
                                .filter { Recommendations.normalize(it) != key }
                                .firstNotNullOfOrNull { find(it) }
                        }
                    series to (series?.let { comments(it.id, 1) } ?: Comments())
                }
            }
            val one = opinions.await()
            val other = readers.await()
            if (one.isFailure && other.isFailure) throw other.exceptionOrNull()!!
            Found(
                opinions = one.getOrNull(),
                series = other.getOrNull()?.first,
                comments = other.getOrNull()?.second ?: Comments(),
                isPartly = one.isFailure || other.isFailure,
            )
        }.also { if (!it.isPartly) known.put(key, it) }
    }

    suspend fun comments(series: Long, page: Int): Comments {
        val answer = json.decodeFromString<CommentAnswer>(
            ask(
                "series/$series/comments/search",
                buildJsonObject {
                    put("page", page)
                    put("perpage", PAGE)
                    put("method", "useful")
                },
            ),
        )
        return read(answer)
    }

    private suspend fun find(title: String): Series? {
        val search = buildJsonObject {
            put("search", Recommendations.clean(title))
            put("perpage", 10)
        }
        return choose(json.decodeFromString<SearchAnswer>(ask("series/search", search)), title)
    }

    private suspend fun ask(path: String, body: JsonObject): String = withTimeout(TIMEOUT) {
        client.newCall(POST(ADDRESS + path, body = body.toString().toRequestBody("application/json".toMediaType())))
            .awaitSuccess()
            .use { it.body.string() }
    }

    private suspend fun <T> attempt(load: suspend () -> T): Result<T> = try {
        Result.success(load())
    } catch (e: CancellationException) {
        if (e !is TimeoutCancellationException) throw e
        Result.failure(e)
    } catch (e: Exception) {
        logcat(LogPriority.WARN, e)
        Result.failure(e)
    }

    @Serializable
    internal data class SearchAnswer(val results: List<Hit> = emptyList())

    /** @param title the one of the names of the series that fits best. */
    @Serializable
    internal data class Hit(@SerialName("hit_title") val title: String? = null, val record: Series)

    /** @param rating from 0 to 10. */
    @Serializable
    data class Series(
        @SerialName("series_id") val id: Long,
        val title: String = "",
        val type: String? = null,
        val url: String? = null,
        @SerialName("bayesian_rating") val rating: Double? = null,
        @SerialName("rating_votes") val votes: Int? = null,
    )

    @Serializable
    internal data class CommentAnswer(
        @SerialName("total_hits") val total: Int = 0,
        val results: List<CommentHit> = emptyList(),
    )

    @Serializable
    internal data class CommentHit(val record: CommentRecord, val metadata: Metadata? = null)

    @Serializable
    internal data class CommentRecord(
        val id: Long,
        val subject: String? = null,
        val content: String? = null,
        val author: Author? = null,
        @SerialName("time_added") val time: Time? = null,
    )

    @Serializable
    internal data class Author(val name: String? = null, @SerialName("user_info") val user: User? = null)

    @Serializable
    internal data class User(val username: String? = null)

    @Serializable
    internal data class Time(val timestamp: Long? = null)

    @Serializable
    internal data class Metadata(@SerialName("author_series_rating") val score: Double? = null)

    internal companion object {
        private const val ADDRESS = "https://api.mangaupdates.com/v1/"
        private const val TIMEOUT = 15_000L

        /** The site never gives fewer. */
        const val PAGE = 25

        val json = Json { ignoreUnknownKeys = true }

        /** The search also finds novels and titles that only look alike. */
        fun choose(answer: SearchAnswer, title: String): Series? = answer.results
            .filter { hit ->
                hit.record.type != "Novel" && listOfNotNull(hit.title, hit.record.title)
                    .any { Recommendations.isSame(Parser.unescapeEntities(it, false), title) }
            }
            .maxByOrNull { it.record.votes ?: 0 }
            ?.record

        fun read(answer: CommentAnswer) = Comments(
            total = answer.total,
            items = answer.results.mapNotNull { (record, metadata) ->
                val text = ReviewText.plain(record.content.orEmpty())
                if (text.isEmpty()) return@mapNotNull null
                Comment(
                    id = record.id,
                    title = ReviewText.plain(record.subject.orEmpty()),
                    text = text,
                    name = record.author?.user?.username ?: record.author?.name,
                    score = metadata?.score?.takeIf { it > 0 },
                    time = record.time?.timestamp?.let { it * 1000 },
                )
            },
        )
    }
}
