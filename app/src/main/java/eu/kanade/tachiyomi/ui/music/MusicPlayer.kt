package eu.kanade.tachiyomi.ui.music

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.Color
import android.net.http.SslError
import android.os.SystemClock
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.webview.WebFailure
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.util.system.isOnline
import eu.kanade.tachiyomi.util.system.setDefaultSettings
import eu.kanade.tachiyomi.util.system.setInferredUserAgent
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * YouTube Music in a web page that stays alive while the user moves through the app. The page does the playing and the
 * signing in; this only shows it, reads what plays and presses its buttons. Use it on the main thread.
 */
@Inject
@SingleIn(AppScope::class)
class MusicPlayer(
    private val context: Context,
    private val network: NetworkHelper,
    private val preferences: UiPreferences,
    private val lyricsSource: LyricsSource,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Lets the page move from one activity to the next
    private val webContext = MutableContextWrapper(context)
    private var webView: WebView? = null
    private var watcher: Job? = null

    /** Whether the page fills the screen. */
    var isOpen by mutableStateOf(false)
        private set
    var isStarted by mutableStateOf(false)
        private set
    var track by mutableStateOf<MusicTrack?>(null)
        private set

    /** In percent. */
    var volume by mutableIntStateOf(preferences.musicVolume.get())
        private set
    var isRepeating by mutableStateOf(preferences.musicRepeat.get())
        private set
    private var volumeBeforeMute = 0

    var sleepTimer by mutableStateOf<SleepTimer?>(null)
        private set
    var lyrics by mutableStateOf<LyricsState>(LyricsState.Loading)
        private set
    private var lyricsJob: Job? = null
    private var lyricsSong: Pair<String, String>? = null

    var hasContent by mutableStateOf(false)
        private set
    var failure by mutableStateOf<WebFailure?>(null)
        private set
    var attempt by mutableIntStateOf(0)
        private set
    var isSwitchingDns by mutableStateOf(false)
        private set
    var url by mutableStateOf(HOME_URL)
        private set

    fun open() {
        isStarted = true
        isOpen = true
    }

    fun close() {
        isOpen = false
        CookieManager.getInstance().flush()
    }

    /** Ends the music and frees its memory. */
    fun stop() {
        watcher?.cancel()
        watcher = null
        webView?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.destroy()
        }
        webView = null
        webContext.baseContext = context
        isOpen = false
        isStarted = false
        track = null
        sleepTimer = null
        hasContent = false
        failure = null
        url = HOME_URL
    }

    /** Shows the page in [container], which takes it from the screen that had it. */
    fun attachTo(container: FrameLayout) {
        if (!isStarted) return
        webContext.baseContext = container.context
        val view = webView ?: createWebView().also {
            webView = it
            load(it, HOME_URL)
        }
        if (view.parent === container) return
        (view.parent as? ViewGroup)?.removeView(view)
        container.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        if (track?.isPlaying == true) keepPlaying()
    }

    /** The page may stop the song when it moves to another screen of the app. */
    private fun keepPlaying() {
        scope.launch {
            delay(MOVE_TIME)
            run("(function(){var v=document.querySelector('video');if(v&&v.paused)v.play()})()")
        }
    }

    /** Must follow every [attachTo], so that a closed screen isn't kept in memory. */
    fun detachFrom(container: FrameLayout) {
        if (webView?.parent !== container) return
        container.removeAllViews()
        webContext.baseContext = context
    }

    /** Returns whether there was a page to go back to. */
    fun goBack(): Boolean {
        val view = webView?.takeIf { it.canGoBack() && failure == null } ?: return false
        view.goBack()
        return true
    }

    fun goHome() = retry(HOME_URL)

    fun retry(target: String = url) {
        val view = webView ?: return
        failure = null
        hasContent = false
        attempt++
        load(view, target)
    }

    fun canSwitchDns(): Boolean = network.webViewDns.canSwitch()

    fun switchDns() {
        if (isSwitchingDns) return
        scope.launch {
            isSwitchingDns = true
            val isSwitched = network.webViewDns.switchToFastest() != null
            isSwitchingDns = false
            if (isSwitched) retry()
        }
    }

    fun togglePlay() {
        run("(function(){var v=document.querySelector('video');if(v){v.paused?v.play():v.pause()}})()")
        track = track?.let { it.copy(isPlaying = !it.isPlaying) }
    }

    private fun pause() {
        run(PAUSE)
        track = track?.copy(isPlaying = false)
    }

    fun sleepAfter(minutes: Int) {
        sleepTimer = SleepTimer.After(minutes, SystemClock.elapsedRealtime() + minutes * 60_000L)
    }

    fun sleepAfterSong() {
        sleepTimer = track?.let { SleepTimer.EndOfSong(it.title) }
    }

    fun cancelSleep() {
        sleepTimer = null
    }

    /** Finds the words of the current song. Asking again for the same song does nothing, unless that failed. */
    fun loadLyrics() {
        val current = track ?: return
        val song = current.title to current.artist
        if (song == lyricsSong && lyrics != LyricsState.Failed) return
        lyricsSong = song
        lyrics = LyricsState.Loading
        lyricsJob?.cancel()
        lyricsJob = scope.launch {
            lyrics = try {
                lyricsSource.find(current)?.let { LyricsState.Ready(it) } ?: LyricsState.None
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "No answer about lyrics" }
                LyricsState.Failed
            }
        }
    }

    /** During an advert that may be skipped by now, this shows the page, whose button only takes a real touch. */
    fun next() {
        webView?.evaluateJavascript(NEXT_OR_ADVERT) { if (it == "true") open() }
    }

    fun previous() = run("window.__yoruna&&__yoruna.call('previoustrack')")

    fun changeVolume(percent: Int) {
        volume = percent.coerceIn(0, 100)
        preferences.musicVolume.set(volume)
        applySound()
    }

    fun toggleMute() {
        if (volume > 0) {
            volumeBeforeMute = volume
            changeVolume(0)
        } else {
            changeVolume(volumeBeforeMute.takeIf { it > 0 } ?: 100)
        }
    }

    fun toggleRepeat() {
        isRepeating = !isRepeating
        preferences.musicRepeat.set(isRepeating)
        applySound()
    }

    private fun applySound() = run(soundScript(volume, isRepeating, preferences.musicAdBlock.get()))

    /** Playing on while the app isn't on the screen is a paid feature of YouTube. */
    fun onAppHidden() {
        val view = webView ?: return
        watcher?.cancel()
        view.evaluateJavascript(PAUSE) {
            if (watcher?.isActive != true) view.onPause()
        }
        track = track?.copy(isPlaying = false)
        CookieManager.getInstance().flush()
    }

    fun onAppShown() {
        val view = webView ?: return
        view.onResume()
        watch(view)
    }

    private fun run(script: String) {
        webView?.evaluateJavascript(script, null)
    }

    private fun load(view: WebView, target: String) {
        scope.launch {
            // Off the main thread, since the first use builds the network client
            withContext(Dispatchers.IO) { network.webViewDns }.apply()
            if (webView === view) view.loadUrl(target)
        }
    }

    private fun watch(view: WebView) {
        watcher?.cancel()
        watcher = scope.launch {
            while (isActive) {
                delay(WATCH_INTERVAL)
                // Again each time, since the page changes its player from song to song
                applySound()
                val json = suspendCancellableCoroutine { continuation ->
                    view.evaluateJavascript(READ_TRACK) { if (continuation.isActive) continuation.resume(it) }
                }
                track = MusicTrack.parse(json)
                val timer = sleepTimer
                timer?.stopsIn(track, SystemClock.elapsedRealtime())?.let {
                    delay(it.seconds)
                    // Changed at the last moment
                    if (sleepTimer !== timer) return@let
                    sleepTimer = null
                    pause()
                    // The page may have started the next song just then
                    delay(MOVE_TIME)
                    pause()
                }
            }
        }
    }

    @SuppressLint("RequiresFeature")
    private fun createWebView(): WebView {
        val view = WebView(webContext)
        // Before anything else. It keeps this sign-in apart from the websites that extensions open.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            ProfileStore.getInstance().getOrCreateProfile(PROFILE)
            WebViewCompat.setProfile(view, PROFILE)
        }
        view.setDefaultSettings()
        view.settings.setSupportMultipleWindows(false)
        view.settings.mediaPlaybackRequiresUserGesture = false
        // With another version than the real one, YouTube ends each song after a minute
        view.setInferredUserAgent()
        view.setBackgroundColor(Color.TRANSPARENT)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            val script = pageControls(preferences.musicAdBlock.get())
            WebViewCompat.addDocumentStartJavaScript(view, script, setOf("https://music.youtube.com"))
        }
        view.webViewClient = Client()
        view.webChromeClient = object : WebChromeClient() {
            /** While a song plays the page asks before it leaves, and without an answer it would never load again. */
            override fun onJsBeforeUnload(view: WebView, url: String, message: String, result: JsResult): Boolean {
                result.confirm()
                return true
            }
        }
        watch(view)
        return view
    }

    private inner class Client : WebViewClient() {
        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            if (url != this@MusicPlayer.url) failure = null
            this@MusicPlayer.url = url
        }

        override fun onPageCommitVisible(view: WebView, url: String) {
            hasContent = true
        }

        override fun onPageFinished(view: WebView, url: String) {
            hasContent = true
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            this@MusicPlayer.url = url
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            // Links that want to open the YouTube app
            return request.url.scheme != "https" && request.url.scheme != "http"
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            logcat(LogPriority.WARN) { "Music page failed: ${error.errorCode} ${error.description}" }
            url = request.url.toString()
            failure = if (context.isOnline()) WebFailure.UNREACHABLE else WebFailure.OFFLINE
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            if (!hasContent) failure = WebFailure.UNSAFE
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // Not handling it kills the app along with the page
            logcat(LogPriority.ERROR) { "Music page renderer gone: crashed=${detail.didCrash()}" }
            stop()
            context.toast(MR.strings.music_stopped, Toast.LENGTH_LONG)
            return true
        }
    }

    internal companion object {
        const val HOME_URL = "https://music.youtube.com/"
        const val PROFILE = "music"
        const val MATCH_PARENT = ViewGroup.LayoutParams.MATCH_PARENT
        val WATCH_INTERVAL = 1.seconds
        val MOVE_TIME = 700.milliseconds

        const val PAUSE = "(function(){var v=document.querySelector('video');if(v)v.pause()})()"

        /** The ear hears half the power as nearly full volume, so the slider follows a curve. */
        fun soundScript(volume: Int, isRepeating: Boolean, isBlockingAds: Boolean): String {
            val share = volume * volume / 10_000.0
            return "window.__yoruna&&__yoruna.sound($share,$isRepeating,$isBlockingAds)"
        }

        fun pageControls(isBlockingAds: Boolean) = "window.__yorunaBlocksAds=$isBlockingAds;$PAGE_CONTROLS"

        /**
         * The page tells the system what plays, which WebView has no place for. This gives it one. It also puts the
         * volume of the app on top of the one that the page sets for each song, without the page noticing.
         *
         * The adverts of a song come in the same answer as the song, so blocking takes them out of that answer. One
         * that still starts is silent and goes to its end.
         */
        const val PAGE_CONTROLS = """
            (function() {
                var handlers = {};
                var native = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'volume');
                var asked = new WeakMap();
                var share = 1;
                var looped = null;
                var blocksAds = window.__yorunaBlocksAds;
                var adParts = ['adPlacements', 'playerAds', 'adSlots', 'adBreakHeartbeatParams'];
                function withoutAds(answer) {
                    if (!blocksAds || !answer || typeof answer !== 'object') return answer;
                    [answer, answer.playerResponse].forEach(function(part) {
                        if (!part || typeof part !== 'object') return;
                        adParts.forEach(function(name) { if (name in part) delete part[name]; });
                    });
                    return answer;
                }
                var parse = JSON.parse;
                JSON.parse = function() { return withoutAds(parse.apply(this, arguments)); };
                var readJson = Response.prototype.json;
                Response.prototype.json = function() { return readJson.call(this).then(withoutAds); };
                function pageVolume(media) {
                    if (!asked.has(media)) asked.set(media, native.get.call(media));
                    return asked.get(media);
                }
                function fit(media) {
                    var wanted = pageVolume(media) * share;
                    if (Math.abs(native.get.call(media) - wanted) > 0.001) native.set.call(media, wanted);
                }
                Object.defineProperty(HTMLMediaElement.prototype, 'volume', {
                    configurable: true,
                    enumerable: true,
                    get: function() { return pageVolume(this); },
                    set: function(value) {
                        native.set.call(this, value * share);
                        asked.set(this, Number(value));
                    }
                });
                document.addEventListener('play', function(event) {
                    if (event.target instanceof HTMLMediaElement) fit(event.target);
                }, true);
                window.__yoruna = {
                    call: function(action) { if (handlers[action]) handlers[action]({ action: action }); },
                    sound: function(newShare, repeat, block) {
                        blocksAds = block;
                        var isAd = !!document.querySelector('.ad-showing');
                        share = isAd && block ? 0 : newShare;
                        var video = document.querySelector('video');
                        if (!video) return;
                        fit(video);
                        if (isAd && block && isFinite(video.duration) && video.duration > 0) {
                            video.currentTime = video.duration;
                        }
                        var loop = repeat && !isAd;
                        if (loop) {
                            video.loop = true;
                            looped = video;
                        } else if (looped) {
                            looped.loop = false;
                            looped = null;
                        }
                    }
                };
                var session = navigator.mediaSession;
                if (session) {
                    var original = session.setActionHandler.bind(session);
                    session.setActionHandler = function(action, handler) {
                        handlers[action] = handler;
                        original(action, handler);
                    };
                    return;
                }
                if (!window.MediaMetadata) {
                    window.MediaMetadata = function(data) {
                        Object.assign(this, { title: '', artist: '', album: '', artwork: [] }, data);
                    };
                }
                Object.defineProperty(navigator, 'mediaSession', {
                    configurable: true,
                    value: {
                        metadata: null,
                        playbackState: 'none',
                        setActionHandler: function(action, handler) { handlers[action] = handler; },
                        setPositionState: function() {}
                    }
                });
            })();
        """

        /** True when an advert waits to be skipped. */
        const val NEXT_OR_ADVERT = """
            (function() {
                var skip = document.querySelector(
                    '.ytp-skip-ad-button,.ytp-ad-skip-button-modern,.ytp-ad-skip-button'
                );
                if (skip && skip.offsetParent) return true;
                if (window.__yoruna) __yoruna.call('nexttrack');
                return false;
            })()
        """

        const val READ_TRACK = """
            (function() {
                var video = document.querySelector('video');
                var session = navigator.mediaSession;
                var data = session && session.metadata;
                if (!video || !data || !data.title) return null;
                var artwork = data.artwork && data.artwork.length ? data.artwork[data.artwork.length - 1].src : null;
                return {
                    title: data.title,
                    artist: data.artist || '',
                    artwork: artwork,
                    isPlaying: !video.paused && !video.ended,
                    position: video.currentTime || 0,
                    duration: isFinite(video.duration) ? video.duration : 0
                };
            })()
        """
    }
}
