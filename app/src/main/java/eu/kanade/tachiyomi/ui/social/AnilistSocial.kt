package eu.kanade.tachiyomi.ui.social

import android.util.LruCache
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.ui.manga.Recommendations
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * What readers on anilist.co think of a title and what the friends of the user read there. Only the title, and the
 * public number of the account for the friends, are sent. Nothing is written there.
 */
@Inject
@SingleIn(AppScope::class)
class AnilistSocial(
    private val network: NetworkHelper,
    private val trackerManager: TrackerManager,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val known = LruCache<String, Opinions>(50)
    private var friends: Friends? = null

    /** @param media null when the title is not known there. */
    data class Opinions(
        val media: Media?,
        val threads: List<Thread> = emptyList(),
        val friends: List<Activity> = emptyList(),
    )

    private data class Friends(val user: Int, val ids: List<Int>, val time: Long)

    private val userId: Int?
        get() = trackerManager.aniList.takeIf { it.isLoggedIn }?.getUsername()?.toIntOrNull()

    val isLoggedIn: Boolean
        get() = userId != null

    suspend fun opinions(title: String): Opinions {
        val key = Recommendations.normalize(title)
        if (key.isEmpty()) return Opinions(null)
        known[key]?.let { return it }
        val media = ask(SEARCH, buildJsonObject { put("search", Recommendations.clean(title)) })
            .media.orEmpty()
            .filter { media -> media.names.any { Recommendations.isSame(it, title) } }
            .maxByOrNull { (if (it.format == "NOVEL") 0 else 1000) + it.reviews?.nodes.orEmpty().size }
        if (media == null || media.isAdult == true) return Opinions(null).also { known.put(key, it) }
        return coroutineScope {
            val threads = async { ask(THREADS, buildJsonObject { put("id", media.id) }).threads.orEmpty() }
            val friends = async {
                val ids = friendIds()
                if (ids.isEmpty()) return@async emptyList()
                ask(
                    FRIENDS_OF_MEDIA,
                    buildJsonObject {
                        put("users", JsonArray(ids.map(::JsonPrimitive)))
                        put("id", media.id)
                    },
                ).mediaList.orEmpty()
            }
            Opinions(media, threads.await(), friends.await())
        }.also { known.put(key, it) }
    }

    /** What friends read last. Empty when the user follows nobody. */
    suspend fun friendActivity(): List<Activity> {
        val ids = friendIds()
        if (ids.isEmpty()) return emptyList()
        return ask(FRIENDS, buildJsonObject { put("users", JsonArray(ids.map(::JsonPrimitive))) })
            .mediaList.orEmpty()
            .filter { it.media != null && it.media.isAdult != true }
    }

    private suspend fun friendIds(): List<Int> {
        val user = userId ?: return emptyList()
        friends?.takeIf { it.user == user && System.currentTimeMillis() - it.time < KEPT }?.let { return it.ids }
        val ids = mutableListOf<Int>()
        for (page in 1..MAX_PAGES) {
            val answer = ask(
                FOLLOWING,
                buildJsonObject {
                    put("user", user)
                    put("page", page)
                },
            )
            ids += answer.following.orEmpty().map { it.id }
            if (answer.pageInfo?.hasNextPage != true) break
        }
        friends = Friends(user, ids, System.currentTimeMillis())
        return ids
    }

    private suspend fun ask(query: String, variables: JsonObject): Page {
        val body = buildJsonObject {
            put("query", query)
            put("variables", variables)
        }
        return withTimeout(TIMEOUT) {
            network.client
                .newCall(POST(ADDRESS, body = body.toString().toRequestBody("application/json".toMediaType())))
                .awaitSuccess()
                .use { json.decodeFromString<Answer>(it.body.string()).data.Page }
        }
    }

    @Serializable
    private data class Answer(val data: Data)

    @Serializable
    private data class Data(val Page: Page)

    @Serializable
    private data class Page(
        val pageInfo: PageInfo? = null,
        val media: List<Media>? = null,
        val threads: List<Thread>? = null,
        val following: List<User>? = null,
        val mediaList: List<Activity>? = null,
    )

    @Serializable
    private data class PageInfo(val hasNextPage: Boolean? = null)

    @Serializable
    data class Media(
        val id: Int,
        val format: String? = null,
        val isAdult: Boolean? = null,
        val siteUrl: String? = null,
        val averageScore: Int? = null,
        val title: Title = Title(),
        val synonyms: List<String?>? = null,
        val coverImage: Picture? = null,
        val reviews: Reviews? = null,
    ) {
        val name: String
            get() = title.english ?: title.romaji.orEmpty()
        val names: List<String>
            get() = listOfNotNull(title.english, title.romaji, title.native) + synonyms.orEmpty().filterNotNull()
    }

    @Serializable
    data class Title(val romaji: String? = null, val english: String? = null, val native: String? = null)

    @Serializable
    data class Picture(val large: String? = null, val medium: String? = null)

    @Serializable
    data class Reviews(val nodes: List<Review>? = null)

    @Serializable
    data class Review(
        val summary: String? = null,
        val score: Int? = null,
        val rating: Int? = null,
        val siteUrl: String? = null,
        val user: User? = null,
    )

    @Serializable
    data class Thread(
        val title: String? = null,
        val replyCount: Int? = null,
        val siteUrl: String? = null,
        val user: User? = null,
    )

    @Serializable
    data class User(
        val id: Int = 0,
        val name: String = "",
        val siteUrl: String? = null,
        val avatar: Picture? = null,
    )

    /** @param score from 0 to 100, 0 when there is none. */
    @Serializable
    data class Activity(
        val status: String? = null,
        val score: Float? = null,
        val progress: Int? = null,
        val user: User? = null,
        val media: Media? = null,
    )

    private companion object {
        const val ADDRESS = "https://graphql.anilist.co"
        const val TIMEOUT = 15_000L
        const val KEPT = 10 * 60_000L

        /** 200 friends, 50 on a page. */
        const val MAX_PAGES = 4

        const val SEARCH =
            "query (\$search: String) { Page(perPage: 8) { media(search: \$search, type: MANGA) { " +
                "id format isAdult siteUrl averageScore title { romaji english native } synonyms " +
                "reviews(sort: RATING_DESC, perPage: 15) { nodes { summary score rating siteUrl user { id name } } } " +
                "} } }"
        const val THREADS =
            "query (\$id: Int) { Page(perPage: 10) { threads(mediaCategoryId: \$id, sort: REPLIED_AT_DESC) { " +
                "title replyCount siteUrl user { id name } } } }"
        const val FOLLOWING =
            "query (\$user: Int!, \$page: Int) { Page(page: \$page, perPage: 50) { pageInfo { hasNextPage } " +
                "following(userId: \$user, sort: ID) { id name } } }"
        const val ACTIVITY =
            "status score(format: POINT_100) progress user { id name siteUrl avatar { medium } } "
        const val FRIENDS =
            "query (\$users: [Int]) { Page(perPage: 50) { mediaList(userId_in: \$users, type: MANGA, " +
                "status_in: [CURRENT, REPEATING, COMPLETED, PAUSED], sort: UPDATED_TIME_DESC) { " +
                ACTIVITY + "media { id isAdult title { romaji english } coverImage { large } } } } }"
        const val FRIENDS_OF_MEDIA =
            "query (\$users: [Int], \$id: Int) { Page(perPage: 50) { mediaList(userId_in: \$users, mediaId: \$id, " +
                "type: MANGA, sort: SCORE_DESC) { " + ACTIVITY + "} } }"
    }
}
