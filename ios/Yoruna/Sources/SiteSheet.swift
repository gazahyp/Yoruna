import SwiftUI
import WebKit

/// The page of a site, for what only a person can do there: show that they are no robot, or sign in.
struct SiteSheet: View {
    @Environment(\.dismiss) private var dismiss
    let url: URL
    /// Called after the page was closed, so that the app can try again.
    var onClose: () -> Void = {}

    var body: some View {
        NavigationStack {
            SitePage(url: url)
                .ignoresSafeArea(edges: .bottom)
                .navigationTitle(url.host() ?? "Situs")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) { Button("Selesai") { dismiss() } }
                    ToolbarItem(placement: .cancellationAction) {
                        Link(destination: url) { Label("Buka di Safari", systemImage: "safari") }
                    }
                }
        }
        .onDisappear {
            Task {
                await Self.keepCookies(of: url)
                onClose()
            }
        }
    }

    /// Gives what the site remembers about this visit to the requests of the app. Other sites are left out.
    @MainActor
    private static func keepCookies(of url: URL) async {
        guard let host = url.host()?.lowercased() else { return }
        for cookie in await WKWebsiteDataStore.default().httpCookieStore.allCookies() where isFor(host, cookie.domain) {
            HTTPCookieStorage.shared.setCookie(cookie)
        }
    }

    /// A cookie of ".site.com" is also for "www.site.com".
    nonisolated static func isFor(_ host: String, _ domain: String) -> Bool {
        let domain = String(domain.lowercased().drop { $0 == "." })
        return !domain.isEmpty && (host == domain || host.hasSuffix("." + domain))
    }
}

private struct SitePage: UIViewRepresentable {
    let url: URL

    func makeUIView(context: Context) -> WKWebView {
        let view = WKWebView()
        view.customUserAgent = WebLoader.agent
        view.allowsBackForwardNavigationGestures = true
        view.load(URLRequest(url: url))
        return view
    }

    func updateUIView(_ view: WKWebView, context: Context) {}
}

/// What to do about an error: try again, or first open the site.
struct ErrorButtons: View {
    let error: Error?
    /// Finds the page of the site.
    let page: () async -> URL?
    let onRetry: () -> Void

    @State private var site: SiteAddress?

    private struct SiteAddress: Identifiable {
        let url: URL
        var id: URL { url }
    }

    var body: some View {
        VStack(spacing: 10) {
            if (error as? WebSiteError)?.isHelpedByVisit == true {
                Button {
                    Task { site = await page().map(SiteAddress.init) }
                } label: {
                    Label("Buka situsnya", systemImage: "safari")
                }
                .buttonStyle(.borderedProminent)
                Button("Coba lagi", action: onRetry).buttonStyle(.bordered)
            } else {
                Button("Coba lagi", action: onRetry).buttonStyle(.borderedProminent)
            }
        }
        .buttonBorderShape(.capsule)
        .sheet(item: $site) { SiteSheet(url: $0.url, onClose: onRetry) }
    }
}
