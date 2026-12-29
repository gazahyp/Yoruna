package eu.kanade.presentation.webview

import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.net.http.SslError
import android.os.Build
import android.os.Message
import android.os.SystemClock
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cafe.adriel.voyager.core.stack.mutableStateStackOf
import com.kevinnzou.web.AccompanistWebChromeClient
import com.kevinnzou.web.AccompanistWebViewClient
import com.kevinnzou.web.LoadingState
import com.kevinnzou.web.WebContent
import com.kevinnzou.web.WebView
import com.kevinnzou.web.WebViewNavigator
import com.kevinnzou.web.WebViewState
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.network.adblock.AdBlocker
import eu.kanade.tachiyomi.network.adblock.requestKinds
import eu.kanade.tachiyomi.util.system.getHtml
import eu.kanade.tachiyomi.util.system.isOnline
import eu.kanade.tachiyomi.util.system.setDefaultSettings
import eu.kanade.tachiyomi.util.system.setUserAgent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.Constants
import tachiyomi.core.common.util.system.logcat
import tachiyomi.presentation.core.components.material.Scaffold
import java.util.concurrent.atomic.AtomicInteger

class WebViewWindow(webContent: WebContent, url: String, val navigator: WebViewNavigator) {
    var state by mutableStateOf(WebViewState(webContent))
    var popupMessage: Message? = null
        private set
    var webView: WebView? = null

    var url by mutableStateOf(url)

    /** Whether a page has been drawn, so there is something to see. */
    var hasContent by mutableStateOf(false)
    var failure by mutableStateOf<WebFailure?>(null)
    var attempt by mutableIntStateOf(0)
        private set

    /** Whether the answer for a new page is still awaited. Set from another thread. */
    @Volatile
    var isPageRequested = false

    /** Goes up with every page that is drawn. */
    var pageCount by mutableIntStateOf(0)

    private val adCounter = AtomicInteger()

    /** Ads kept away from this page. */
    var adCount by mutableIntStateOf(0)
        private set

    /** Runs on the threads that load a page. */
    fun countAd() {
        adCount = adCounter.incrementAndGet()
    }

    fun forgetAds() {
        adCounter.set(0)
        adCount = 0
    }

    constructor(popupMessage: Message, url: String, navigator: WebViewNavigator) :
        this(WebContent.NavigatorOnly, url, navigator) {
        this.popupMessage = popupMessage
    }

    /** A refused page leaves the one before it in place. */
    val isPageBehindFailure: Boolean
        get() = failure == WebFailure.UNSAFE && hasContent

    fun showPage() {
        failure = null
        webView?.url?.let { url = it }
    }

    fun startOver() {
        failure = null
        hasContent = false
        attempt++
    }
}

/** Something that was kept closed. */
private class BlockedPage(val url: String, val isPopup: Boolean)

@Composable
fun WebViewScreenContent(
    onNavigateUp: () -> Unit,
    initialTitle: String?,
    url: String,
    defaultUserAgentProvider: () -> String,
    onShare: (String) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onClearCookies: (String) -> Unit,
    canSwitchDns: () -> Boolean,
    onSwitchDns: suspend () -> Boolean,
    adBlocker: AdBlocker,
    headers: Map<String, String> = emptyMap(),
    onUrlChange: (String) -> Unit = {},
) {
    val coroutineScope = rememberCoroutineScope()

    val windowStack = remember {
        mutableStateStackOf(
            WebViewWindow(
                WebContent.Url(url = url, additionalHttpHeaders = headers),
                url,
                WebViewNavigator(coroutineScope),
            ),
        )
    }

    val currentWindow = windowStack.lastItemOrNull!!
    val navigator = currentWindow.navigator

    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    val currentUrl = currentWindow.url
    LaunchedEffect(currentUrl) { onUrlChange(currentUrl) }
    var isSwitchingDns by remember { mutableStateOf(false) }
    var showCloudflareHelp by remember { mutableStateOf(false) }
    var hideCloudflareHelp by remember { mutableStateOf(false) }
    var isActive by remember { mutableStateOf(true) }
    var blockedPage by remember { mutableStateOf<BlockedPage?>(null) }
    // Pages that were opened from the message about a blocked one
    val wantedPages = remember { mutableSetOf<String>() }
    val probes = remember { mutableSetOf<PopupProbe>() }

    DisposableEffect(Unit) {
        onDispose {
            isActive = false
            probes.forEach { it.cancel() }
            probes.clear()
            // A page that was left would keep its memory, and its sound
            windowStack.items.forEach { window ->
                window.webView?.let {
                    (it.parent as? ViewGroup)?.removeView(it)
                    it.destroy()
                }
                window.webView = null
            }
        }
    }

    val headersHost = remember { url.toUri().host }

    fun windowOf(view: WebView) = windowStack.items.find { it.webView === view }

    val popState = remember<() -> Unit> {
        {
            if (windowStack.size == 1) {
                onNavigateUp()
            } else {
                windowStack.pop()
            }
        }
    }

    val webClient = remember {
        object : AccompanistWebViewClient() {
            private var lastCrash = 0L

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                val window = windowOf(view) ?: return
                window.isPageRequested = false
                url?.let {
                    // The error page of a site starts with the address of that site
                    if (it != window.url) window.failure = null
                    window.url = it
                }
            }

            override fun onPageCommitVisible(view: WebView, url: String?) {
                super.onPageCommitVisible(view, url)
                windowOf(view)?.let { window ->
                    window.hasContent = true
                    window.pageCount++
                    // A refused page is never drawn, so this is another one
                    if (window.failure == WebFailure.UNSAFE) window.failure = null
                }
                // Pages without a color of their own expect white paper
                view.setBackgroundColor(Color.WHITE)
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                windowOf(view)?.hasContent = true
                scope.launch {
                    val html = view.getHtml()
                    showCloudflareHelp = "window._cf_chl_opt" in html || "Ray ID is" in html
                }
            }

            override fun doUpdateVisitedHistory(
                view: WebView,
                url: String?,
                isReload: Boolean,
            ) {
                super.doUpdateVisitedHistory(view, url, isReload)
                url?.let { windowOf(view)?.url = it }
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val window = windowOf(view)
                if (request.isForMainFrame) {
                    window?.isPageRequested = true
                    window?.forgetAds()
                    return null
                }
                if (window == null || !adBlocker.isActiveOn(window.url)) return null
                val url = request.url.toString()
                if (!url.startsWith("http")) return null
                val requestHeaders = request.requestHeaders.orEmpty()
                val kinds = requestKinds(url, requestHeaders)
                if (!adBlocker.blocks(url, requestHeaders["Referer"] ?: window.url, kinds)) return null
                window.countAd()
                return emptyResponse(kinds, requestHeaders["Origin"])
            }

            /** Pages send the reader to an ad, right away or after a tap on something else. */
            private fun isForcedAd(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val page = windowOf(view)?.url ?: return false
                val url = request.url.toString()
                if (!adBlocker.isActiveOn(page) || adBlocker.isSameSite(url, page)) return false
                if (request.url.host in wantedPages) return false
                val isTappedLink = request.hasGesture() && !request.isRedirect && url == view.tappedLink()
                if (!adBlocker.blocks(url, page, if (isTappedLink) "popup" else AdBlocker.KIND_NEW_PAGE)) return false
                windowOf(view)?.countAd()
                blockedPage = BlockedPage(url, isPopup = false)
                return true
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest?, error: WebResourceError?) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame != true) return
                logcat(LogPriority.WARN) { "Web page failed: ${error?.errorCode} ${error?.description}" }
                val window = windowOf(view) ?: return
                window.url = request.url.toString()
                window.failure = if (view.context.isOnline()) WebFailure.UNREACHABLE else WebFailure.OFFLINE
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel()
                val window = windowOf(view) ?: return
                // Parts of a page, like an image, can be missing without harm
                if (!window.isPageRequested && window.hasContent) return
                logcat(LogPriority.WARN) { "Web page refused, certificate problem ${error.primaryError}" }
                window.isPageRequested = false
                window.url = error.url
                window.failure = WebFailure.UNSAFE
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val url = request?.url?.toString() ?: return false

                // Links to other apps would replace the page with an error
                if (request.url.scheme?.lowercase() !in WEB_SCHEMES) return true

                if (view != null && isForcedAd(view, request)) return true

                // Only send source headers to the source itself
                if (request.url.host != headersHost) return false

                // Only open valid web urls
                if (url.startsWith("http") || url.startsWith("https")) {
                    if (url != view?.url) {
                        view?.loadUrl(url, headers)
                        return true
                    }
                }

                return false
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                // Not handling it kills the app along with the page
                logcat(LogPriority.ERROR) {
                    "WebView renderer gone: crashed=${detail.didCrash()}, " +
                        "priority=${detail.rendererPriorityAtExit()}, url=${windowOf(view)?.url}"
                }
                val window = windowOf(view) ?: return true
                // All pages share the renderer and none of them can be used again
                val target = window.url
                val now = SystemClock.elapsedRealtime()
                val isRepeated = lastCrash != 0L && now - lastCrash < CRASH_REPEAT_MS
                lastCrash = now
                windowStack.items.dropLast(1).forEach { it.webView?.destroy() }
                val pageHeaders = if (target.toUri().host == headersHost) headers else emptyMap()
                windowStack.replaceAll(
                    WebViewWindow(
                        // A page that stops again right away would go on forever
                        if (isRepeated) WebContent.NavigatorOnly else WebContent.Url(target, pageHeaders),
                        target,
                        WebViewNavigator(coroutineScope),
                    ).apply { if (isRepeated) failure = WebFailure.CRASHED },
                )
                return true
            }
        }
    }

    val background = MaterialTheme.colorScheme.background.toArgb()
    val fullScreen = remember { WebFullScreen() }

    fun setUp(webView: WebView) {
        webView.setDefaultSettings()
        // No white flash before the first page is there
        webView.setBackgroundColor(background)

        // Debug mode (chrome://inspect/#devices)
        if (BuildConfig.DEBUG &&
            0 != webView.context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE
        ) {
            WebView.setWebContentsDebuggingEnabled(true)
        }

        webView.setUserAgent(headers["user-agent"] ?: defaultUserAgentProvider())

        val density = webView.resources.displayMetrics.density
        webView.setOnScrollChangeListener { _, _, top, _, oldTop ->
            if (windowStack.lastItemOrNull?.webView !== webView) return@setOnScrollChangeListener
            fullScreen.onScroll(
                top = top / density,
                change = (top - oldTop) / density,
                isLong = webView.contentHeight * density > webView.height * 1.5f,
            )
        }

        // Without this a file link leaves an empty tab
        webView.setDownloadListener { fileUrl, _, _, _, _ ->
            if (fileUrl.startsWith("http")) onOpenInBrowser(fileUrl)
            if (windowOf(webView)?.hasContent == false) popState()
        }
    }

    fun openWantedPopup(view: WebView, opener: WebViewWindow, message: Message) {
        val page = opener.url
        val tappedLink = view.tappedLink()
        val webView = WebView(view.context)
        setUp(webView)
        val probe = PopupProbe(
            webView = webView,
            isWanted = { adBlocker.isPopupWanted(it, page, tappedLink) },
            onDecided = { probe, show, target ->
                probes -= probe
                if (show) {
                    val window =
                        WebViewWindow(WebContent.NavigatorOnly, target ?: page, WebViewNavigator(coroutineScope))
                    window.webView = webView
                    window.hasContent = probe.hasContent
                    windowStack.push(window)
                } else {
                    // Not from inside its own callback
                    webView.post { webView.destroy() }
                    opener.countAd()
                    if (target?.startsWith("http") == true) blockedPage = BlockedPage(target, isPopup = true)
                }
            },
        )
        probes += probe
        probe.start(message)
    }

    val webChromeClient = remember {
        object : AccompanistWebChromeClient() {
            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message,
            ): Boolean {
                // if it wasn't initiated by a user gesture, we should ignore it like a normal browser would
                if (!isUserGesture) return false
                val opener = windowOf(view)
                if (opener != null && adBlocker.isActiveOn(opener.url)) {
                    openWantedPopup(view, opener, resultMsg)
                } else {
                    windowStack.push(WebViewWindow(resultMsg, opener?.url ?: url, WebViewNavigator(coroutineScope)))
                }
                return true
            }

            override fun onCloseWindow(window: WebView) {
                if (windowStack.size > 1 && windowStack.lastItemOrNull?.webView === window) popState()
            }

            override fun onJsAlert(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
                if (!isActive) {
                    result.confirm()
                    return true
                }
                return super.onJsAlert(view, url, message, result)
            }

            override fun onJsConfirm(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
                if (!isActive) {
                    result.cancel()
                    return true
                }
                return super.onJsConfirm(view, url, message, result)
            }

            override fun onJsPrompt(
                view: WebView,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult,
            ): Boolean {
                if (!isActive) {
                    result.cancel()
                    return true
                }
                return super.onJsPrompt(view, url, message, defaultValue, result)
            }
        }
    }

    fun initializePopup(webView: WebView, message: Message): WebView {
        val transport = message.obj as WebView.WebViewTransport
        transport.webView = webView
        message.sendToTarget()
        return webView
    }

    BackHandler(windowStack.size > 1, popState)
    // Added only now, so that it comes before the one of the page
    if (fullScreen.isPinned) BackHandler { fullScreen.isPinned = false }

    val retry = {
        currentWindow.startOver()
        // Reload does nothing for a page that never arrived
        navigator.loadUrl(currentUrl, if (currentUrl.toUri().host == headersHost) headers else emptyMap())
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(currentWindow, currentWindow.pageCount) {
        val webView = currentWindow.webView ?: return@LaunchedEffect
        val page = currentWindow.url
        if (currentWindow.pageCount == 0 || !adBlocker.isActiveOn(page)) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            hideAdBoxes(webView) { names -> adBlocker.hidingCss(page, names) }
        }
    }

    LaunchedEffect(blockedPage) {
        if (blockedPage == null) return@LaunchedEffect
        delay(BLOCKED_MESSAGE_MS)
        blockedPage = null
    }

    // Read again after the switch below was used
    var isBlockingAds by remember(currentUrl) { mutableStateOf(adBlocker.isActiveOn(currentUrl)) }

    // A new page or a problem comes with its address and its buttons
    LaunchedEffect(currentWindow, currentUrl, currentWindow.failure) { fullScreen.showBars() }
    val isFull = fullScreen.isOn && currentWindow.failure == null
    SystemBars(visible = !isFull)

    val loadingState = currentWindow.state.loadingState
    val isLoading = loadingState !is LoadingState.Finished && currentWindow.failure == null

    Scaffold(
        // The page draws itself. A copy of it in the glass layer makes it flicker.
        glassContent = false,
    ) { contentPadding ->
        var topHeight by remember { mutableIntStateOf(0) }
        var bottomHeight by remember { mutableIntStateOf(0) }
        val direction = LocalLayoutDirection.current
        val pagePadding = if (isFull) {
            PaddingValues()
        } else {
            with(LocalDensity.current) {
                PaddingValues(
                    start = contentPadding.calculateStartPadding(direction),
                    top = topHeight.toDp(),
                    end = contentPadding.calculateEndPadding(direction),
                    bottom = bottomHeight.toDp(),
                )
            }
        }
        Box(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pagePadding),
            ) {
                // We need to key the WebView composable to the window object since simply updating the WebView composable will
                // not cause it to re-invoke the WebView factory and render the new current window's WebView. This lets us
                // completely reset the WebView composable when the current window switches.
                key(currentWindow) {
                    WebView(
                        state = currentWindow.state,
                        modifier = Modifier.fillMaxSize(),
                        navigator = navigator,
                        onCreated = ::setUp,

                        onDispose = { webView ->
                            val window = windowStack.items.find { it.webView == webView }
                            if (window == null) {
                                // If we couldn't find any window on the stack that owns this WebView, it means that we can
                                // safely dispose of it because the window containing it has been closed.
                                webView.destroy()
                            } else {
                                // The composable is being disposed but the WebView object is not.
                                // When the WebView element is recomposed, we will want the WebView to resume from its state
                                // before it was unmounted, we won't want it to reset back to its original target.
                                window.state.content = WebContent.NavigatorOnly
                            }
                        },
                        client = webClient,
                        chromeClient = webChromeClient,
                        factory = { context ->
                            currentWindow.webView
                                ?: WebView(context).also { webView ->
                                    currentWindow.webView = webView
                                    currentWindow.popupMessage?.let {
                                        initializePopup(webView, it)
                                    }
                                }
                        },
                    )
                }

                key(currentWindow) {
                    WebStatusCover(
                        hasContent = currentWindow.hasContent,
                        failure = currentWindow.failure,
                        host = currentUrl.toUri().host?.removePrefix("www.") ?: currentUrl,
                        attempt = currentWindow.attempt,
                        isSwitchingDns = isSwitchingDns,
                        onRetry = retry,
                        onSwitchDns = {
                            scope.launch {
                                isSwitchingDns = true
                                val isSwitched = onSwitchDns()
                                isSwitchingDns = false
                                if (isSwitched) retry()
                            }
                            Unit
                        }.takeIf { canSwitchDns() },
                        onOpenInBrowser = { onOpenInBrowser(currentUrl) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                WebProgress(
                    loadingState = loadingState,
                    modifier = Modifier.align(Alignment.TopCenter),
                )

                CloudflareHelp(
                    visible = showCloudflareHelp && !hideCloudflareHelp,
                    onOpen = { uriHandler.openUri(Constants.URL_HELP) },
                    onClose = { hideCloudflareHelp = true },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )

                BlockedPageMessage(
                    host = blockedPage?.url?.toUri()?.host?.removePrefix("www."),
                    isPopup = blockedPage?.isPopup == true,
                    onOpen = {
                        blockedPage?.let { page ->
                            page.url.toUri().host?.let(wantedPages::add)
                            if (page.isPopup) {
                                windowStack.push(
                                    WebViewWindow(WebContent.Url(page.url), page.url, WebViewNavigator(coroutineScope)),
                                )
                            } else {
                                navigator.loadUrl(page.url)
                            }
                        }
                        blockedPage = null
                    },
                    onClose = { blockedPage = null },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            AnimatedVisibility(
                visible = !isFull,
                enter = slideInVertically { -it },
                exit = slideOutVertically { -it },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                WebTopBar(
                    modifier = Modifier.onSizeChanged { topHeight = it.height },
                    title = currentWindow.state.pageTitle ?: initialTitle,
                    url = currentUrl,
                    isLoading = isLoading,
                    onClose = onNavigateUp,
                    onCloseTab = popState.takeIf { windowStack.size > 1 },
                    onReload = {
                        if (currentWindow.hasContent && currentWindow.failure == null) navigator.reload() else retry()
                    },
                    onStop = navigator::stopLoading,
                    adCount = currentWindow.adCount,
                    isBlockingAds = isBlockingAds,
                    onBlockAds = {
                        scope.launch {
                            adBlocker.setActiveOn(currentUrl, it)
                            isBlockingAds = adBlocker.isActiveOn(currentUrl)
                            navigator.reload()
                        }
                    },
                )
            }
            AnimatedVisibility(
                visible = !isFull,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                WebBottomBar(
                    canGoBack = navigator.canGoBack || currentWindow.isPageBehindFailure,
                    canGoForward = navigator.canGoForward,
                    onBack = {
                        if (currentWindow.isPageBehindFailure) currentWindow.showPage() else navigator.navigateBack()
                    },
                    onForward = navigator::navigateForward,
                    onShare = { onShare(currentUrl) },
                    onOpenInBrowser = { onOpenInBrowser(currentUrl) },
                    onClearCookies = { onClearCookies(currentUrl) },
                    onFullScreen = { fullScreen.isPinned = true },
                    modifier = Modifier.onSizeChanged { bottomHeight = it.height },
                )
            }
            if (isFull && fullScreen.isPinned) {
                LeaveFullScreen(
                    onClick = { fullScreen.isPinned = false },
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
        }
    }
}

/** Hides the clock and the buttons of the phone too. They come back with a swipe from the edge. */
@Composable
private fun SystemBars(visible: Boolean) {
    val window = LocalActivity.current?.window ?: return
    LaunchedEffect(window, visible) {
        window.useCutout(!visible)
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        if (visible) {
            bars.show(WindowInsetsCompat.Type.systemBars())
        } else {
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(window) {
        onDispose {
            window.useCutout(false)
            WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

/** Without this a black bar stays next to the camera when the bars are gone. */
private fun Window.useCutout(use: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    val mode = if (use) {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    } else {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
    }
    if (attributes.layoutInDisplayCutoutMode != mode) {
        attributes = attributes.apply { layoutInDisplayCutoutMode = mode }
    }
}

/** The address of the link under the last tap. */
private fun WebView.tappedLink(): String? {
    val hit = hitTestResult
    return hit.extra.takeIf {
        hit.type == WebView.HitTestResult.SRC_ANCHOR_TYPE || hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
    }
}

private const val BLOCKED_MESSAGE_MS = 6_000L
private const val CRASH_REPEAT_MS = 60_000L
private val WEB_SCHEMES = setOf("http", "https", "about", "blob", "data", "javascript")
