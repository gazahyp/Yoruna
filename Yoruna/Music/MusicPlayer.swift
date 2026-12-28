import AVFoundation
import Observation
import SwiftUI
import WebKit

struct MusicTrack: Decodable, Equatable {
    var title: String
    var artist: String
    var artwork: String
    var isPlaying: Bool
    var position: Double
    var duration: Double

    /// The length comes a moment after the title, and helps to find the right recording.
    var lyricsKey: [String] { [title, artist, duration > 0 ? "1" : ""] }

    var progress: Double { duration > 0 ? min(1, max(0, position / duration)) : 0 }
}

/// YouTube Music as a web page that goes on while the user reads. The login stays in the web data of this app.
@MainActor
@Observable
final class MusicPlayer: NSObject, WKNavigationDelegate, WKUIDelegate {
    static let home = URL(string: "https://music.youtube.com/")!

    private(set) var isOpen = false
    private(set) var isStarted = false
    private(set) var isLoading = false
    private(set) var track: MusicTrack?
    private(set) var errorText: String?
    private(set) var lyrics = LyricsState.loading
    var sleepTimer: SleepTimer?
    /// The reader covers the whole app, so it shows the music icon itself.
    var isReading = false

    var isRepeating: Bool { didSet { keep(isRepeating, "musicRepeat") } }
    var blocksAds: Bool { didSet { keep(blocksAds, "musicAdBlock") } }
    var showsLyrics: Bool { didSet { keep(showsLyrics, "musicLyrics") } }

    @ObservationIgnored private var page: WKWebView?
    @ObservationIgnored private var timer: Timer?
    @ObservationIgnored private var isStopping = false
    @ObservationIgnored private var lyricsSong: [String]?
    @ObservationIgnored private var lyricsTask: Task<Void, Never>?

    override init() {
        let store = UserDefaults.standard
        isRepeating = store.bool(forKey: "musicRepeat")
        blocksAds = store.object(forKey: "musicAdBlock") as? Bool ?? true
        showsLyrics = store.bool(forKey: "musicLyrics")
        super.init()
        #if DEBUG
        // A song without sound for the pictures of the test
        if let title = store.string(forKey: "ujiLagu") {
            track = MusicTrack(title: title, artist: "", artwork: "", isPlaying: true, position: 12, duration: 0)
        }
        #endif
    }

    private func keep(_ value: Bool, _ key: String) {
        UserDefaults.standard.set(value, forKey: key)
        applySound()
    }

    var webView: WKWebView {
        if let page { return page }
        let setup = WKWebViewConfiguration()
        setup.allowsInlineMediaPlayback = true
        setup.mediaTypesRequiringUserActionForPlayback = []
        setup.applicationNameForUserAgent = "Version/18.0 Mobile/15E148 Safari/604.1"
        // In the world of the page itself, since it changes what the page reads
        let controls = "if (location.hostname === 'music.youtube.com') { window.__yorunaBlocksAds = \(blocksAds); \(Self.pageControls) }"
        setup.userContentController.addUserScript(
            WKUserScript(source: controls, injectionTime: .atDocumentStart, forMainFrameOnly: true, in: .page)
        )
        let view = WKWebView(frame: .zero, configuration: setup)
        view.navigationDelegate = self
        view.uiDelegate = self
        view.allowsBackForwardNavigationGestures = true
        view.isOpaque = false
        view.backgroundColor = .black
        page = view
        return view
    }

    func open() {
        isOpen = true
        guard !isStarted else { return }
        isStarted = true
        try? AVAudioSession.sharedInstance().setCategory(.playback)
        load(Self.home)
        timer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
            Task { @MainActor [weak self] in await self?.readTrack() }
        }
    }

    func close() { isOpen = false }

    /// Ends the music and frees the page. The login stays.
    func stop() {
        timer?.invalidate()
        timer = nil
        page?.loadHTMLString("", baseURL: nil)
        page = nil
        track = nil
        sleepTimer = nil
        isStarted = false
        isOpen = false
    }

    func goBack() { if page?.canGoBack == true { page?.goBack() } }
    func goHome() { load(Self.home) }
    func retry() { load(page?.url ?? Self.home) }

    func togglePlay() { run("const v = document.querySelector('video'); if (v) { v.paused ? v.play() : v.pause() }") }
    func next() { run("window.__yoruna ? __yoruna.call('nexttrack', '.next-button') : 0") }
    func previous() { run("window.__yoruna ? __yoruna.call('previoustrack', '.previous-button') : 0") }

    private func pause() { run("document.querySelector('video')?.pause()") }

    private func applySound() {
        page?.evaluateJavaScript("window.__yoruna && __yoruna.sound(\(isRepeating), \(blocksAds)); null", completionHandler: nil)
    }

    func sleep(after minutes: Int) {
        sleepTimer = .after(minutes: minutes, end: .now.addingTimeInterval(Double(minutes) * 60))
    }

    func sleepAfterSong() { sleepTimer = track.map { .endOfSong(title: $0.title) } }

    /// Finds the words of the current song. Asking again for the same song does nothing, unless that failed.
    func loadLyrics() {
        guard let track else { return }
        let song = track.lyricsKey
        if song == lyricsSong, lyrics != .failed { return }
        lyricsSong = song
        lyrics = .loading
        lyricsTask?.cancel()
        lyricsTask = Task {
            let state: LyricsState
            do {
                state = try await LyricsSource.find(track).map { .ready($0) } ?? .missing
            } catch {
                state = .failed
            }
            if !Task.isCancelled { lyrics = state }
        }
    }

    private func load(_ url: URL) {
        errorText = nil
        isLoading = true
        webView.load(URLRequest(url: url))
    }

    private func run(_ script: String) {
        page?.evaluateJavaScript("{ \(script) }; null", completionHandler: nil)
        Task {
            try? await Task.sleep(for: .milliseconds(250))
            await readTrack()
        }
    }

    /// The adverts of a song come in the same answer as the song, so blocking takes them out of that answer. One that
    /// still starts is silent and goes to its end. The page also tells here how to move to another song.
    private static let pageControls = """
    (() => {
      const handlers = {};
      const adParts = ['adPlacements', 'playerAds', 'adSlots', 'adBreakHeartbeatParams'];
      let blocksAds = window.__yorunaBlocksAds;
      let looped = null;
      let silenced = null;
      const withoutAds = (answer) => {
        if (!blocksAds || !answer || typeof answer !== 'object') return answer;
        for (const part of [answer, answer.playerResponse]) {
          if (part && typeof part === 'object') for (const name of adParts) if (name in part) delete part[name];
        }
        return answer;
      };
      const parse = JSON.parse;
      JSON.parse = function() { return withoutAds(parse.apply(this, arguments)); };
      const readJson = Response.prototype.json;
      Response.prototype.json = function() { return readJson.call(this).then(withoutAds); };
      const session = navigator.mediaSession;
      if (session) {
        const original = session.setActionHandler.bind(session);
        session.setActionHandler = (action, handler) => { handlers[action] = handler; original(action, handler); };
      }
      window.__yoruna = {
        call: (action, button) => {
          if (handlers[action]) handlers[action]({ action });
          else document.querySelector(button)?.click();
        },
        sound: (repeats, blocks) => {
          blocksAds = blocks;
          const video = document.querySelector('video');
          if (!video) return;
          const isAd = !!document.querySelector('.ad-showing');
          if (isAd && blocks) {
            if (!video.muted) { video.muted = true; silenced = video; }
            if (isFinite(video.duration) && video.duration > 0) video.currentTime = video.duration;
          } else if (silenced) {
            silenced.muted = false;
            silenced = null;
          }
          if (repeats && !isAd) {
            video.loop = true;
            looped = video;
          } else if (looped) {
            looped.loop = false;
            looped = null;
          }
        }
      };
    })();
    """

    private static let trackScript = """
    (() => {
      const m = navigator.mediaSession && navigator.mediaSession.metadata;
      const v = document.querySelector('video');
      if (!m || !m.title || !v) return '';
      const art = m.artwork && m.artwork.length ? m.artwork[m.artwork.length - 1].src : '';
      return JSON.stringify({title: m.title, artist: m.artist || '', artwork: art, isPlaying: !v.paused,
        position: v.currentTime || 0, duration: isFinite(v.duration) ? v.duration : 0});
    })()
    """

    private func readTrack() async {
        guard let page else { return }
        // Again each time, since the page changes its player from song to song
        applySound()
        let text = try? await page.evaluateJavaScript(Self.trackScript) as? String
        let value = text.flatMap { try? JSONDecoder().decode(MusicTrack.self, from: Data($0.utf8)) }
        if value != track { track = value }
        await stopWhenAsleep()
    }

    private func stopWhenAsleep() async {
        guard !isStopping, let timer = sleepTimer, let seconds = timer.stopsIn(track) else { return }
        isStopping = true
        defer { isStopping = false }
        try? await Task.sleep(for: .seconds(seconds))
        guard sleepTimer == timer else { return }
        sleepTimer = nil
        pause()
        // The page may have started the next song just then
        try? await Task.sleep(for: .milliseconds(700))
        pause()
    }

    func webView(_ webView: WKWebView, didCommit navigation: WKNavigation!) { errorText = nil }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) { isLoading = false }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) { fail(error) }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        fail(error)
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) { retry() }

    /// Links that want a new window open in the same page.
    func webView(
        _ webView: WKWebView,
        createWebViewWith configuration: WKWebViewConfiguration,
        for navigationAction: WKNavigationAction,
        windowFeatures: WKWindowFeatures
    ) -> WKWebView? {
        if navigationAction.targetFrame == nil { webView.load(navigationAction.request) }
        return nil
    }

    private func fail(_ error: Error) {
        isLoading = false
        let code = (error as NSError).code
        // 102 is a page that turned into something else, such as another app
        if code == NSURLErrorCancelled || code == 102 { return }
        errorText = error.localizedDescription
    }
}
