package eu.kanade.presentation.webview

import android.graphics.Bitmap
import android.os.Message
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.util.Base64
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** An empty answer that a page accepts as a success, so it does not wait or complain. */
internal fun emptyResponse(kinds: String, origin: String?): WebResourceResponse {
    val type = when (kinds.substringBefore(',')) {
        "subdocument" -> "text/html"
        "script" -> "application/javascript"
        "stylesheet" -> "text/css"
        "image" -> "image/gif"
        else -> "text/plain"
    }
    val body = if (type == "image/gif") EMPTY_GIF else ByteArray(0)
    val headers = if (origin == null) {
        mapOf("Access-Control-Allow-Origin" to "*")
    } else {
        mapOf("Access-Control-Allow-Origin" to origin, "Access-Control-Allow-Credentials" to "true")
    }
    return WebResourceResponse(type, "utf-8", 200, "OK", headers, ByteArrayInputStream(body))
}

/**
 * Hides the empty boxes of blocked ads, also those that come later. Runs until it is cancelled.
 *
 * [css] gives the style for the class and id names of the page, or without names the style every page of this site needs.
 */
internal suspend fun hideAdBoxes(webView: WebView, css: (names: String?) -> String) {
    val first = withContext(Dispatchers.Default) { css(null) }
    webView.evaluate("$PAGE_SCRIPT.add(${JSONObject.quote(first)})")
    var wait = 200.milliseconds
    while (true) {
        val names = webView.evaluate("$PAGE_SCRIPT.take()")
            ?.let { runCatching { JSONTokener(it).nextValue() as? String }.getOrNull() }
        if (!names.isNullOrEmpty()) {
            val more = withContext(Dispatchers.Default) { css(names) }
            if (more.isNotEmpty()) webView.evaluate("$PAGE_SCRIPT.add(${JSONObject.quote(more)})")
        }
        delay(wait)
        wait = (wait * 2).coerceAtMost(3.seconds)
    }
}

private suspend fun WebView.evaluate(script: String): String? = suspendCancellableCoroutine { continuation ->
    evaluateJavascript(script) { if (continuation.isActive) continuation.resume(it) }
}

/**
 * Looks at the first address of a new tab before the tab is shown. Everything here runs on the main thread,
 * except [isWanted].
 *
 * [onDecided] gets true for a tab to show, and the address if there is one. The view belongs to the caller then.
 */
internal class PopupProbe(
    val webView: WebView,
    private val isWanted: (String) -> Boolean,
    private val onDecided: (PopupProbe, show: Boolean, url: String?) -> Unit,
) {
    var hasContent = false
        private set
    private var isDecided = false

    private val showBlank = Runnable { decide(true, null) }

    fun start(message: Message) {
        webView.webViewClient = Client()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onCloseWindow(window: WebView) = decide(false, null)
        }
        (message.obj as WebView.WebViewTransport).webView = webView
        message.sendToTarget()
        // The page may write into the new tab instead of opening an address
        webView.postDelayed(showBlank, BLANK_TAB_MS)
    }

    fun cancel() {
        isDecided = true
        webView.removeCallbacks(showBlank)
        webView.stopLoading()
        webView.destroy()
    }

    private fun decide(show: Boolean, url: String?) {
        if (isDecided) return
        isDecided = true
        webView.removeCallbacks(showBlank)
        if (!show) webView.stopLoading()
        onDecided(this, show, url)
    }

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url.toString()
            if (url.startsWith(BLANK_PAGE)) return false
            val show = url.startsWith("http") && isWanted(url)
            decide(show, url)
            return !show
        }

        // A few new tabs start without asking the function above
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val url = request.url.toString()
            if (isDecided || !request.isForMainFrame || !url.startsWith("http")) return null
            val show = isWanted(url)
            view.post { decide(show, url) }
            return if (show) null else emptyResponse("subdocument", null)
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            if (url != null && url.startsWith("http")) decide(isWanted(url), url)
        }

        override fun onPageCommitVisible(view: WebView, url: String?) {
            hasContent = true
        }
    }
}

private const val BLANK_PAGE = "about:"
private const val BLANK_TAB_MS = 1_500L
private val EMPTY_GIF = Base64.getDecoder().decode("R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7")

/** Gives an object with `add(css)` and `take()`, which returns names that were not there before. */
private val PAGE_SCRIPT = """
(function () {
  var key = Symbol.for('y.page');
  if (window[key]) return window[key];
  var seen = new Set(), changed = true;
  new MutationObserver(function () { changed = true; }).observe(document, {
    subtree: true, childList: true, attributes: true, attributeFilter: ['class', 'id']
  });
  var page = {
    add: function (css) {
      if (!css) return;
      try {
        var sheet = new CSSStyleSheet();
        sheet.replaceSync(css);
        document.adoptedStyleSheets = document.adoptedStyleSheets.concat(sheet);
      } catch (e) {
        var style = document.createElement('style');
        style.textContent = css;
        (document.head || document.documentElement).appendChild(style);
      }
    },
    take: function () {
      if (!changed) return '';
      changed = false;
      var fresh = [];
      function note(name) {
        if (name.length > 100 || seen.has(name)) return;
        if (fresh.length >= 3000) { changed = true; return; }
        seen.add(name);
        fresh.push(name);
      }
      document.querySelectorAll('[class],[id]').forEach(function (e) {
        var id = e.getAttribute('id');
        if (id && !/\s/.test(id)) note('#' + id);
        e.classList.forEach(function (c) { note('.' + c); });
      });
      return fresh.join('\n');
    }
  };
  Object.defineProperty(window, key, { value: page });
  return page;
})()
""".trim()
