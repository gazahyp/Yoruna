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

    @ObservationIgnored private var page: WKWebView?
    @ObservationIgnored private var timer: Timer?

    var webView: WKWebView {
        if let page { return page }
        let setup = WKWebViewConfiguration()
        setup.allowsInlineMediaPlayback = true
        setup.mediaTypesRequiringUserActionForPlayback = []
        setup.applicationNameForUserAgent = "Version/18.0 Mobile/15E148 Safari/604.1"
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
        isStarted = false
        isOpen = false
    }

    func goBack() { if page?.canGoBack == true { page?.goBack() } }
    func goHome() { load(Self.home) }
    func retry() { load(page?.url ?? Self.home) }

    func togglePlay() { run("const v = document.querySelector('video'); if (v) { v.paused ? v.play() : v.pause() }") }
    func next() { run("document.querySelector('.next-button')?.click()") }
    func previous() { run("document.querySelector('.previous-button')?.click()") }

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
        let text = try? await page.evaluateJavaScript(Self.trackScript) as? String
        let value = text.flatMap { try? JSONDecoder().decode(MusicTrack.self, from: Data($0.utf8)) }
        if value != track { track = value }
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
