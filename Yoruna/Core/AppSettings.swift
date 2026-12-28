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

enum TranslateEngine: String, CaseIterable, Identifiable {
    case online, phone

    var id: String { rawValue }

    var name: String {
        switch self {
        case .online: "Google (online)"
        case .phone: "Di iPhone"
        }
    }
}

enum TranslateTextSize: String, CaseIterable, Identifiable {
    case small, normal, large

    var id: String { rawValue }

    var name: String {
        switch self {
        case .small: "Kecil"
        case .normal: "Normal"
        case .large: "Besar"
        }
    }

    var scale: CGFloat {
        switch self {
        case .small: 0.85
        case .normal: 1
        case .large: 1.25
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
    /// The site that Jelajah shows, or empty for MangaDex.
    private(set) var source: String { didSet { save(source, "source") } }
    private(set) var recentSources: [String] { didSet { save(recentSources, "recentSources") } }
    var dataSaver: DataSaver { didSet { save(dataSaver.rawValue, "dataSaver") } }
    var translatesPages: Bool { didSet { save(translatesPages, "translatesPages") } }
    var translateTo: String { didSet { save(translateTo, "translateTo") } }
    var translateEngine: TranslateEngine { didSet { save(translateEngine.rawValue, "translateEngine") } }
    /// Empty to use the language of the chapter.
    var translateFrom: String { didSet { save(translateFrom, "translateFrom") } }
    var translateTextSize: TranslateTextSize { didSet { save(translateTextSize.rawValue, "translateTextSize") } }
    /// How many pages are translated before the reader gets there.
    var translateAhead: Int { didSet { save(translateAhead, "translateAhead") } }
    /// Whether the user knows that the text of a page goes to Google.
    var hasToldAboutGoogle: Bool { didSet { save(hasToldAboutGoogle, "hasToldAboutGoogle") } }
    var nightFilter: NightFilter { didSet { save(nightFilter.rawValue, "nightFilter") } }
    /// 0 when it is off.
    var eyeBreakMinutes: Int { didSet { save(eyeBreakMinutes, "eyeBreakMinutes") } }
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
        source = store.string(forKey: "source") ?? ""
        recentSources = store.stringArray(forKey: "recentSources") ?? []
        dataSaver = DataSaver(rawValue: store.string(forKey: "dataSaver") ?? "") ?? .off
        translatesPages = store.bool(forKey: "translatesPages")
        translateTo = store.string(forKey: "translateTo") ?? "id"
        translateEngine = TranslateEngine(rawValue: store.string(forKey: "translateEngine") ?? "") ?? .online
        translateFrom = store.string(forKey: "translateFrom") ?? ""
        translateTextSize = TranslateTextSize(rawValue: store.string(forKey: "translateTextSize") ?? "") ?? .normal
        translateAhead = store.object(forKey: "translateAhead") as? Int ?? 2
        hasToldAboutGoogle = store.bool(forKey: "hasToldAboutGoogle")
        nightFilter = NightFilter(rawValue: store.string(forKey: "nightFilter") ?? "") ?? .off
        eyeBreakMinutes = store.integer(forKey: "eyeBreakMinutes")
        // The first answer takes a moment, so ask before a page needs it
        _ = Connection.shared
        dns = DnsChoice(rawValue: store.string(forKey: "dns") ?? "") ?? .cloudflare
        dns.apply()
    }

    func open(source id: String) {
        source = id
        guard !id.isEmpty else { return }
        recentSources = Array(([id] + recentSources.filter { $0 != id }).prefix(4))
    }

    private func save(_ value: Any, _ key: String) {
        store.set(value, forKey: key)
    }
}
