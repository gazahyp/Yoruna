package eu.kanade.tachiyomi.source.website

import android.annotation.SuppressLint
import android.content.Context
import android.view.View.MeasureSpec
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.util.system.WebViewUtil
import eu.kanade.tachiyomi.util.system.getHtml
import eu.kanade.tachiyomi.util.system.setDefaultSettings
import eu.kanade.tachiyomi.util.system.setUserAgent
import eu.kanade.tachiyomi.util.system.toWebViewHeaders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import okhttp3.Headers
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Opens pages that only fill in once their scripts have run, which a plain download never sees. */
@Inject
@SingleIn(AppScope::class)
class WebsiteBrowser(
    private val context: Context,
    private val network: NetworkHelper,
) {
    /** A WebView is heavy, so pages wait for each other. */
    private val mutex = Mutex()

    val nothingFoundMessage: String
        get() = context.stringResource(MR.strings.website_nothing_found)

    /**
     * Waits until [count] finds something in the page and stops growing. Returns null when that doesn't happen in time.
     */
    suspend fun load(url: String, headers: Headers, count: (Document) -> Int): Document? {
        if (!WebViewUtil.supportsWebView(context)) return null
        return mutex.withLock {
            network.webViewDns.apply()
            withContext(Dispatchers.Main) { render(url, headers, count) }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun render(url: String, headers: Headers, count: (Document) -> Int): Document? {
        var isGone = false
        val webView = WebView(context)
        try {
            webView.setDefaultSettings()
            webView.setUserAgent(headers["User-Agent"] ?: network.defaultUserAgentProvider())
            // Only the addresses of the images matter
            webView.settings.blockNetworkImage = true
            webView.webViewClient = object : WebViewClient() {
                // Links into other apps
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    return request.url.scheme !in setOf("http", "https")
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    // Not handling it kills the app
                    isGone = true
                    return true
                }
            }
            // A tall page, since many lists only fill in what is on the screen
            webView.measure(
                MeasureSpec.makeMeasureSpec(PAGE_WIDTH, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(PAGE_HEIGHT, MeasureSpec.EXACTLY),
            )
            webView.layout(0, 0, PAGE_WIDTH, PAGE_HEIGHT)
            webView.loadUrl(url, headers.toWebViewHeaders())

            var found: Document? = null
            var lastCount = 0
            withTimeoutOrNull(MAX_WAIT) {
                while (!isGone) {
                    delay(CHECK_INTERVAL)
                    if (isGone) break
                    val location = webView.url ?: continue
                    val html = webView.getHtml()
                    val document = withContext(Dispatchers.Default) { parse(html, location) }
                    val size = withContext(Dispatchers.Default) { count(document) }
                    if (size == 0) continue
                    found = document
                    if (size == lastCount) break
                    lastCount = size
                }
            }
            return found
        } finally {
            if (!isGone) webView.stopLoading()
            webView.destroy()
        }
    }

    private companion object {
        const val PAGE_WIDTH = 1080
        const val PAGE_HEIGHT = 12000
        val MAX_WAIT = 15.seconds
        val CHECK_INTERVAL = 700.milliseconds

        /** [html] comes out of the page as a JSON string. */
        fun parse(html: String, location: String): Document {
            return Jsoup.parse(runCatching { Json.decodeFromString<String>(html) }.getOrDefault(""), location)
        }
    }
}
