package eu.kanade.tachiyomi.ui.social

import eu.kanade.tachiyomi.ui.manga.Recommendations
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.roundToInt

/**
 * What one phone hands to another as a QR code or a file: a list of comics, or the taste of a reader. It holds titles
 * and where they come from. It never holds pictures, because the other side must be able to open it without a doubt.
 */
@Serializable
class SharedComics(
    @ProtoNumber(1) val kind: Int = LIST,
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(3) val owner: String = "",
    @ProtoNumber(4) val sources: List<Source> = emptyList(),
    @ProtoNumber(5) val comics: List<Comic> = emptyList(),
    /** How many comics the owner has. Only for a taste. */
    @ProtoNumber(6) val total: Int = 0,
    /** Four bytes for each title of the owner, so that both can be compared in a small QR code. */
    @ProtoNumber(7) val hashes: ByteArray = ByteArray(0),
    @ProtoNumber(8) val genres: List<String> = emptyList(),
) {
    @Serializable
    data class Source(@ProtoNumber(1) val id: Long = 0, @ProtoNumber(2) val name: String = "")

    @Serializable
    data class Comic(
        @ProtoNumber(1) val title: String = "",
        @ProtoNumber(2) val url: String = "",
        /** The place in [sources]. */
        @ProtoNumber(3) val source: Int = -1,
    )

    val isTaste: Boolean
        get() = kind == TASTE

    fun sourceOf(comic: Comic): Source? = sources.getOrNull(comic.source)

    fun toBytes(): ByteArray {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(ProtoBuf.encodeToByteArray(serializer(), this)) }
        return bytes.toByteArray()
    }

    fun toText(): String = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(toBytes())

    /** Null when it does not fit in a QR code that a phone can still read from a screen. */
    fun toQrText(): String? = toText().takeIf { it.length <= QR_LENGTH }

    /** @param percent how alike both are, [shared] the titles of the reader that the friend also has. */
    data class Match(val percent: Int, val shared: List<String>, val recommended: List<String>)

    /** Compares this taste of a friend with the titles and favourite genres of the reader. */
    fun match(titles: List<String>, myGenres: List<String>): Match {
        val theirs = buildSet {
            val buffer = ByteBuffer.wrap(hashes)
            while (buffer.remaining() >= Int.SIZE_BYTES) add(buffer.getInt())
        }
        val mine = titles.distinctBy(Recommendations::normalize)
        val shared = mine.filter { hashOf(it) in theirs }
        val smaller = minOf(mine.size, theirs.size)
        // Half of the smaller library is already as good as it gets
        val byTitle = if (smaller == 0) 0f else (2f * shared.size / smaller).coerceAtMost(1f)
        val a = myGenres.map { it.lowercase() }.toSet()
        val b = genres.map { it.lowercase() }.toSet()
        val byGenre = if (a.isEmpty() || b.isEmpty()) byTitle else a.intersect(b).size.toFloat() / minOf(a.size, b.size)
        return Match(
            percent = (100 * (TITLE_WEIGHT * byTitle + (1 - TITLE_WEIGHT) * byGenre)).roundToInt(),
            shared = shared,
            recommended = comics.map { it.title }
                .filter { title -> mine.none { Recommendations.isSame(it, title) } },
        )
    }

    companion object {
        const val LIST = 1
        const val TASTE = 2
        const val EXTENSION = "yoruna"

        private const val PREFIX = "yoruna:"
        private const val QR_LENGTH = 1000
        private const val TITLE_WEIGHT = 0.6f

        private const val MAX_BYTES = 5 * 1024 * 1024
        const val MAX_COMICS = 2000
        private const val MAX_TITLE = 300
        private const val MAX_URL = 2000
        private const val MAX_NAME = 60

        /** @param comics the title, the address at the source, and the source of each comic. */
        fun list(name: String, owner: String, comics: List<Triple<String, String, Source>>): SharedComics {
            val sources = comics.map { it.third }.distinctBy { it.id }
            val places = sources.withIndex().associate { (index, source) -> source.id to index }
            return SharedComics(
                kind = LIST,
                name = name,
                owner = owner,
                sources = sources,
                comics = comics.take(MAX_COMICS).map { (title, url, source) ->
                    Comic(title, url, places.getValue(source.id))
                },
            )
        }

        /** @param titles all titles, the most read first. Those at the end are left out until it fits in a QR code. */
        fun taste(owner: String, titles: List<String>, genres: List<String>): SharedComics {
            var hashCount = 150
            var favouriteCount = 12
            while (true) {
                val hashes = titles.take(hashCount).map(::hashOf).distinct()
                val taste = SharedComics(
                    kind = TASTE,
                    owner = owner,
                    comics = titles.take(favouriteCount).map { Comic(title = it.take(MAX_SHORT_TITLE)) },
                    total = titles.size,
                    hashes = ByteBuffer.allocate(hashes.size * Int.SIZE_BYTES).apply {
                        hashes.forEach(::putInt)
                    }.array(),
                    genres = genres.take(8).map { it.take(30) },
                )
                if (taste.toQrText() != null || favouriteCount == 0) return taste
                hashCount = (hashCount - 15).coerceAtLeast(30)
                favouriteCount--
            }
        }

        private const val MAX_SHORT_TITLE = 60

        fun isShared(text: String): Boolean = text.trim().startsWith(PREFIX)

        /** Null for anything that Yoruna did not make. The text comes from others, so nothing in it is trusted. */
        fun parse(text: String): SharedComics? {
            if (!isShared(text)) return null
            val bytes = try {
                Base64.getUrlDecoder().decode(text.trim().removePrefix(PREFIX))
            } catch (_: IllegalArgumentException) {
                return null
            }
            return parse(bytes)
        }

        fun parse(bytes: ByteArray): SharedComics? {
            return try {
                val plain = GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readLimited() } ?: return null
                ProtoBuf.decodeFromByteArray(serializer(), plain).cleaned()
            } catch (_: Exception) {
                null
            }
        }

        private fun GZIPInputStream.readLimited(): ByteArray? {
            val bytes = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = read(buffer)
                if (count < 0) return bytes.toByteArray()
                if (bytes.size() + count > MAX_BYTES) return null
                bytes.write(buffer, 0, count)
            }
        }

        private fun SharedComics.cleaned(): SharedComics? {
            if (kind != LIST && kind != TASTE) return null
            val clean = comics.take(MAX_COMICS)
                .map { it.copy(title = it.title.plain(MAX_TITLE)) }
                .filter { it.title.isNotEmpty() && it.url.length <= MAX_URL && it.url.none(Char::isISOControl) }
                .filter { kind == TASTE || (it.url.isNotEmpty() && it.source in sources.indices) }
            if (kind == LIST && clean.isEmpty()) return null
            return SharedComics(
                kind = kind,
                name = name.plain(MAX_NAME),
                owner = owner.plain(MAX_NAME),
                sources = sources.map { it.copy(name = it.name.plain(MAX_NAME)) },
                comics = clean,
                total = total.coerceAtLeast(0),
                hashes = hashes,
                genres = genres.take(20).map { it.plain(MAX_NAME) }.filter { it.isNotEmpty() },
            )
        }

        /** One line without hidden characters, such as those that turn the direction of the text. */
        private fun String.plain(length: Int): String {
            return map { if (it.isWhitespace()) ' ' else it }
                .filter { !it.isISOControl() && it.category != CharCategory.FORMAT }
                .joinToString("")
                .trim()
                .take(length)
        }

        private fun hashOf(title: String): Int = Recommendations.normalize(title).hashCode()
    }
}
