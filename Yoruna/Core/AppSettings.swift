import Foundation
import Network
import Observation

enum ReadingMode: String, CaseIterable, Identifiable {
    case strip, leftToRight, rightToLeft

    var id: String { rawValue }

    var name: String {
        switch self {
        case .strip: "Gulir ke bawah"
        case .leftToRight: "Halaman, kiri ke kanan"
        case .rightToLeft: "Halaman, kanan ke kiri"
        }
    }
}

enum DnsChoice: String, CaseIterable, Identifiable {
    case system, cloudflare, google, quad9, adguard

    var id: String { rawValue }

    var name: String {
        switch self {
        case .system: "Bawaan iPhone"
        case .cloudflare: "Cloudflare"
        case .google: "Google"
        case .quad9: "Quad9"
        case .adguard: "AdGuard"
        }
    }

    private var server: (url: String, addresses: [String])? {
        switch self {
        case .system: nil
        case .cloudflare: ("https://cloudflare-dns.com/dns-query", ["1.1.1.1", "1.0.0.1"])
        case .google: ("https://dns.google/dns-query", ["8.8.8.8", "8.8.4.4"])
        case .quad9: ("https://dns.quad9.net/dns-query", ["9.9.9.9", "149.112.112.112"])
        case .adguard: ("https://unfiltered.adguard-dns.com/dns-query", ["94.140.14.140", "94.140.14.141"])
        }
    }

    /// Applies to the requests of the app itself. Web pages use the resolver of the system.
    func apply() {
        let context = NWParameters.PrivacyContext.default
        guard let server, let url = URL(string: server.url) else {
            context.requireEncryptedNameResolution(false, fallbackResolver: nil)
            return
        }
        let endpoints = server.addresses.map { NWEndpoint.hostPort(host: NWEndpoint.Host($0), port: 443) }
        context.requireEncryptedNameResolution(true, fallbackResolver: .https(url, serverAddresses: endpoints))
    }
}

enum DataSaver: String, CaseIterable, Identifiable {
    case off, cellular, always

    var id: String { rawValue }

    var name: String {
        switch self {
        case .off: "Mati"
        case .cellular: "Hanya saat data seluler"
        case .always: "Selalu"
        }
    }

    var isOn: Bool {
        switch self {
        case .off: false
        case .cellular: Connection.shared.isCellular
        case .always: true
        }
    }
}

/// Knows whether the phone is on mobile data now.
final class Connection {
    static let shared = Connection()
    private let monitor = NWPathMonitor()

    private init() { monitor.start(queue: .global(qos: .utility)) }

    var isCellular: Bool { monitor.currentPath.isExpensive || monitor.currentPath.isConstrained }
}

@Observable
final class AppSettings {
    var theme: AppTheme { didSet { save(theme.rawValue, "theme") } }
    var readingMode: ReadingMode { didSet { save(readingMode.rawValue, "readingMode") } }
    var columns: Int { didSet { save(columns, "columns") } }
    var scrollSpeed: Double { didSet { save(scrollSpeed, "scrollSpeed") } }
    var showsMusicBubble: Bool { didSet { save(showsMusicBubble, "musicBubble") } }
    var language: String { didSet { save(language, "language") } }
    var dataSaver: DataSaver { didSet { save(dataSaver.rawValue, "dataSaver") } }
    var translatesPages: Bool { didSet { save(translatesPages, "translatesPages") } }
    var translateTo: String { didSet { save(translateTo, "translateTo") } }
    var dns: DnsChoice {
        didSet {
            save(dns.rawValue, "dns")
            dns.apply()
        }
    }

    @ObservationIgnored private let store: UserDefaults

    init(store: UserDefaults = .standard) {
        self.store = store
        theme = AppTheme(rawValue: store.string(forKey: "theme") ?? "") ?? .kacaMalam
        readingMode = ReadingMode(rawValue: store.string(forKey: "readingMode") ?? "") ?? .strip
        columns = store.object(forKey: "columns") as? Int ?? 3
        scrollSpeed = store.object(forKey: "scrollSpeed") as? Double ?? 90
        showsMusicBubble = store.object(forKey: "musicBubble") as? Bool ?? true
        language = store.string(forKey: "language") ?? "id"
        dataSaver = DataSaver(rawValue: store.string(forKey: "dataSaver") ?? "") ?? .off
        translatesPages = store.bool(forKey: "translatesPages")
        translateTo = store.string(forKey: "translateTo") ?? "id"
        // The first answer takes a moment, so ask before a page needs it
        _ = Connection.shared
        dns = DnsChoice(rawValue: store.string(forKey: "dns") ?? "") ?? .cloudflare
        dns.apply()
    }

    private func save(_ value: Any, _ key: String) {
        store.set(value, forKey: key)
    }
}
