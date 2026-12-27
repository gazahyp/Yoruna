import Foundation
import Observation

/// Looks on GitHub for a newer version. Installing it stays with the user, since iPhone apps can't replace themselves.
@MainActor
@Observable
final class AppUpdate {
    struct Release: Decodable, Equatable {
        let tag_name: String
        let html_url: URL

        var version: String { tag_name.hasPrefix("v") ? String(tag_name.dropFirst()) : tag_name }
    }

    private(set) var available: Release?

    nonisolated static var installedVersion: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? ""
    }

    func check() async {
        #if DEBUG
        if let version = UserDefaults.standard.string(forKey: "ujiVersi") {
            available = Release(tag_name: version, html_url: URL(string: "https://github.com/gazahyp/Yoruna-iOS/releases")!)
            return
        }
        #endif
        let address = URL(string: "https://api.github.com/repos/gazahyp/Yoruna-iOS/releases/latest")!
        guard let (data, _) = try? await URLSession.shared.data(from: address),
              let release = try? JSONDecoder().decode(Release.self, from: data) else { return }
        available = Self.isNewer(release.version, than: Self.installedVersion) ? release : nil
    }

    nonisolated static func isNewer(_ version: String, than installed: String) -> Bool {
        version.compare(installed, options: .numeric) == .orderedDescending
    }
}
