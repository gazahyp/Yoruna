package eu.kanade.tachiyomi.source.website

import androidx.compose.runtime.Immutable
import eu.kanade.tachiyomi.util.lang.Hash
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** A site the user added by its address. The [id] stays the same when the name or address changes. */
@Immutable
@Serializable
data class Website(
    val id: Long,
    val name: String,
    /** The page that lists the titles. */
    val url: String,
) {
    companion object {
        /** Puts these sites under their own header in the source list. */
        const val LANG = "web"

        fun create(name: String, url: HttpUrl): Website {
            val id = Hash.sha256("$LANG/$url").take(16).toULong(16).toLong() and Long.MAX_VALUE
            return Website(id, name.ifBlank { defaultName(url) }, url.toString())
        }

        /** Accepts what people type, such as "example.com". Returns null when it can't be an address. */
        fun parseUrl(text: String): HttpUrl? {
            val trimmed = text.trim()
            if (trimmed.isEmpty() || trimmed.any(Char::isWhitespace)) return null
            val url = (if ("://" in trimmed) trimmed else "https://$trimmed").toHttpUrlOrNull() ?: return null
            return url.takeIf { '.' in it.host || it.host == "localhost" }
        }

        private fun defaultName(url: HttpUrl): String = url.host.removePrefix("www.")
    }
}
