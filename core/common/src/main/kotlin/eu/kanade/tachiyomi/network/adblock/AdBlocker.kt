package eu.kanade.tachiyomi.network.adblock

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.NetworkPreferences
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import tachiyomi.core.common.util.system.logcat
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.days

/**
 * Decides what is an ad on web pages, with the filter engine of the Brave browser.
 *
 * The app brings filter lists along, so it works at once and offline. Newer ones are fetched now and then and
 * take effect at the next start of the app.
 */
@Inject
@SingleIn(AppScope::class)
class AdBlocker(
    @AppCoroutineScope private val scope: CoroutineScope,
    private val context: Context,
    private val network: NetworkHelper,
    private val preferences: NetworkPreferences,
) {
    private val mutex = Mutex()

    @Volatile
    private var filter = 0L
    private var isRefreshTried = false

    private val directory by lazy { File(context.noBackupFilesDir, "adblock") }

    /** Named after the app version, because every version can bring other lists and another engine. */
    private val compiled by lazy {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        File(directory, "filter-${PackageInfoCompat.getLongVersionCode(info)}.dat")
    }

    /** Call this before a page loads. Until then nothing is blocked. */
    suspend fun prepare() {
        if (!preferences.webAdBlock.get() || !NativeAds.isAvailable) return
        withContext(Dispatchers.IO) {
            mutex.withLock {
                try {
                    if (filter == 0L) filter = NativeAds.open(compiled.path)
                    if (filter == 0L) {
                        compile()
                        filter = NativeAds.open(compiled.path)
                    }
                } catch (e: IOException) {
                    logcat(LogPriority.ERROR, e) { "Ad filter is not available" }
                }
            }
        }
        scope.launch(Dispatchers.IO) { refresh() }
    }

    fun isActiveOn(page: String): Boolean {
        if (filter == 0L || !preferences.webAdBlock.get()) return false
        val host = siteOf(page) ?: return false
        return host !in preferences.webAdBlockAllowed.get()
    }

    /** Turning it on for one site also turns on the switch in the settings, or nothing would happen. */
    suspend fun setActiveOn(page: String, active: Boolean) {
        val host = siteOf(page) ?: return
        val allowed = preferences.webAdBlockAllowed.get()
        preferences.webAdBlockAllowed.set(if (active) allowed - host else allowed + host)
        if (active) {
            preferences.webAdBlock.set(true)
            prepare()
        }
    }

    /** [page] is the address that asks for [url], and [kinds] come from [requestKinds]. */
    fun blocks(url: String, page: String, kinds: String): Boolean {
        return filter != 0L && NativeAds.blocks(filter, url, page, kinds)
    }

    /** Whether a new tab for [target] is something the reader asked for. */
    fun isPopupWanted(target: String, page: String, tappedLink: String?): Boolean {
        return when {
            isSameSite(target, page) -> true
            blocks(target, page, KIND_NEW_PAGE) -> false
            else -> target == tappedLink || isSignIn(target)
        }
    }

    fun isSameSite(a: String, b: String) = NativeAds.isAvailable && NativeAds.isSameSite(a, b)

    /** CSS that hides the boxes ads leave behind. See [NativeAds.selectors]. */
    fun hidingCss(page: String, names: String? = null): String {
        if (filter == 0L) return ""
        return NativeAds.selectors(filter, page, names).orEmpty()
            .lineSequence()
            .filter { it.isNotBlank() }
            // One rule for each, because one mistake makes a whole rule invalid
            .joinToString("\n") { "$it{display:none!important}" }
    }

    private fun compile() {
        directory.mkdirs()
        val copies = mutableListOf<File>()
        try {
            val lists = FilterList.entries.mapNotNull { list ->
                val fetched = File(directory, list.fileName)
                when {
                    fetched.exists() -> fetched
                    list.isBundled -> File(directory, "${list.fileName}.tmp").also { copy ->
                        copies += copy
                        context.assets.open("adblock/${list.fileName}").use { input ->
                            copy.outputStream().use { input.copyTo(it) }
                        }
                    }
                    else -> null
                }
            }
            if (!NativeAds.compile(lists.map { it.path }.toTypedArray(), compiled.path)) {
                throw IOException("Filter lists were not compiled")
            }
            directory.listFiles { file -> file.extension == "dat" && file != compiled }?.forEach { it.delete() }
        } finally {
            copies.forEach { it.delete() }
        }
    }

    private suspend fun refresh() = mutex.withLock {
        val now = System.currentTimeMillis()
        val age = now - preferences.webAdListsFetchedAt.get()
        // A negative age comes from a clock that was wrong before
        if (isRefreshTried || age in 0..REFRESH_AFTER) return@withLock
        isRefreshTried = true
        try {
            directory.mkdirs()
            FilterList.entries.forEach { fetch(it) }
            compile()
            preferences.webAdListsFetchedAt.set(now)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Ad filter lists were not refreshed" }
        }
    }

    private suspend fun fetch(list: FilterList) {
        val partial = File(directory, "${list.fileName}.tmp")
        try {
            network.client.newCall(GET(list.url)).awaitSuccess().use { response ->
                partial.outputStream().use { response.body.byteStream().copyTo(it) }
            }
            // The answer of a Wi-Fi sign-in page is not a list
            if (!looksLikeFilterList(partial)) throw IOException("Not a filter list: ${list.url}")
            if (!partial.renameTo(File(directory, list.fileName))) throw IOException("${list.fileName} was not saved")
        } finally {
            partial.delete()
        }
    }

    companion object {
        /** For a page of its own, in this tab or a new one. */
        const val KIND_NEW_PAGE = "popup,subdocument"

        private val REFRESH_AFTER = 4.days.inWholeMilliseconds
    }
}

private enum class FilterList(val fileName: String, val url: String, val isBundled: Boolean = true) {
    EASYLIST("easylist.txt", "https://easylist.to/easylist/easylist.txt"),
    EASYPRIVACY("easyprivacy.txt", "https://easylist.to/easylist/easyprivacy.txt"),
    INDONESIA(
        "abpindo.txt",
        "https://raw.githubusercontent.com/ABPindo/indonesianadblockrules/master/subscriptions/abpindo.txt",
    ),
    MOBILE("mobile.txt", "https://filters.adtidy.org/extension/ublock/filters/11.txt", isBundled = false),
}

internal fun looksLikeFilterList(file: File): Boolean {
    if (file.length() < 10_000) return false
    val first = file.useLines { lines -> lines.firstOrNull { it.isNotBlank() } }?.trimStart('\uFEFF') ?: return false
    return first.startsWith("[Adblock") || first.startsWith("!")
}

/** The host without `www.`, or null for a page without an address on the web. */
internal fun siteOf(page: String): String? = page.toHttpUrlOrNull()?.host?.removePrefix("www.")

/**
 * What a page may want to do with this address, as types of the filter lists. A web view does not say it, so this
 * looks at the request. An unclear one has two types.
 */
fun requestKinds(url: String, headers: Map<String, String>): String {
    fun header(name: String) = headers.entries.find { it.key.equals(name, ignoreCase = true) }?.value.orEmpty()

    val accept = header("Accept")
    when {
        accept.startsWith("text/html") -> return "subdocument"
        accept.startsWith("text/css") -> return "stylesheet"
        accept.startsWith("image/") -> return "image"
    }
    val name = url.substringBefore('#').substringBefore('?').substringAfterLast('/')
    return when (name.substringAfterLast('.', "").lowercase()) {
        "js", "mjs" -> "script"
        "css" -> "stylesheet"
        "jpg", "jpeg", "png", "gif", "webp", "avif", "svg", "ico" -> "image"
        "woff", "woff2", "ttf", "otf" -> "font"
        "mp4", "webm", "m3u8", "mp3", "m4a", "ogg" -> "media"
        "json" -> "xhr"
        else -> if (header("Range").isNotEmpty()) "media" else "script,xhr"
    }
}

/** Sites open their sign-in with Google and the like in a new tab. */
internal fun isSignIn(url: String): Boolean {
    val address = url.toHttpUrlOrNull() ?: return false
    if (!address.isHttps) return false
    return SIGN_IN_HOSTS.any { address.host == it || address.host.endsWith(".$it") } ||
        address.pathSegments.any { it.lowercase() in SIGN_IN_PATHS }
}

private val SIGN_IN_HOSTS = setOf(
    "accounts.google.com",
    "appleid.apple.com",
    "discord.com",
    "facebook.com",
    "github.com",
    "login.live.com",
    "login.microsoftonline.com",
    "oauth.telegram.org",
    "patreon.com",
    "paypal.com",
    "twitter.com",
    "x.com",
)
private val SIGN_IN_PATHS = setOf("oauth", "oauth2", "authorize")
