import Foundation
import Observation

/// Looks on GitHub for a newer version. Installing it stays with the user, since iPhone apps can't replace themselves.
@MainActor
@Observable
final class AppUpdate {
    struct Release: Decodable, Equatable {
        let tag_name: String
        let html_url: URL
        var body: String?
        var assets: [Asset]?

        struct Asset: Decodable, Equatable {
            let name: String
            let browser_download_url: URL
        }

        /// The file for iPhone. A release can also be for Android only.
        var app: URL? { assets?.first { $0.name.hasSuffix(".ipa") }?.browser_download_url }

        var version: String { tag_name.hasPrefix("v") ? String(tag_name.dropFirst()) : tag_name }
    }

    enum Status: Equatable {
        case unknown, checking, latest, failed
    }

    /// Adds Yoruna to AltStore, which then also installs the updates.
    nonisolated static let store = URL(string: "https://altstore.io/source/gazahyp.github.io/Yoruna/apps.json")!

    private(set) var available: Release?
    private(set) var status = Status.unknown
    private(set) var lastCheck: Date?

    nonisolated static var installedVersion: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? ""
    }

    func check() async {
        guard status != .checking else { return }
        status = .checking
        defer { if status == .checking { status = .failed } }
        #if DEBUG
        if let version = UserDefaults.standard.string(forKey: "ujiVersi") {
            available = Release(tag_name: version, html_url: URL(string: "https://github.com/gazahyp/Yoruna/releases")!, body: "- Contoh catatan pembaruan")
            status = .unknown
            return
        }
        #endif
        let address = URL(string: "https://api.github.com/repos/gazahyp/Yoruna/releases?per_page=20")!
        guard let (data, response) = try? await URLSession.shared.data(from: address),
              (response as? HTTPURLResponse)?.statusCode == 200,
              let releases = try? JSONDecoder().decode([Release].self, from: data) else { return }
        available = Self.newest(in: releases, after: Self.installedVersion)
        lastCheck = .now
        status = .latest
    }

    /// The newest release for iPhone, when it is newer than the installed one.
    nonisolated static func newest(in releases: [Release], after installed: String) -> Release? {
        releases.filter { $0.app != nil && isNewer($0.version, than: installed) }
            .max { isNewer($1.version, than: $0.version) }
    }

    nonisolated static func isNewer(_ version: String, than installed: String) -> Bool {
        version.compare(installed, options: .numeric) == .orderedDescending
    }
}
