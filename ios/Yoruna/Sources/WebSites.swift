import CryptoKit
import Foundation
import Observation

/// A site that comics can be read from. `engine.js` knows the rest of what `sites.json` says about it.
struct WebSite: Decodable, Identifiable, Hashable {
    struct Options: Decodable, Hashable {
        let supportsLatest: Bool?
    }

    let id: String
    let name: String
    /// Such as "id" or "pt-BR".
    let lang: String
    let url: String
    /// Whether there are comics for adults between the others.
    let mixed: Bool?
    let set: Options?

    var hasLatest: Bool { self.set?.supportsLatest != false }
    var host: String { (URL(string: url)?.host() ?? url).replacingOccurrences(of: "www.", with: "") }

    static func languageName(_ code: String) -> String {
        let name = Locale(identifier: "id").localizedString(forIdentifier: code) ?? code
        return name.prefix(1).uppercased() + name.dropFirst()
    }
}

/// What `engine.js` tells about comics, chapters and pages.
enum WebData {
    struct Comic: Decodable {
        let url: String
        let title: String
        let cover: String
        let author: String
        let summary: String
        let status: String
        let tags: [String]

        func manga(of site: WebSite) -> Manga {
            let state = switch status {
            case "ongoing": "Berjalan"
            case "completed": "Tamat"
            case "hiatus": "Hiatus"
            case "cancelled": "Dihentikan"
            default: ""
            }
            return Manga(
                id: Manga.webID(site: site.id, address: url),
                origin: .web,
                title: title,
                author: author,
                summary: summary,
                status: state,
                tags: tags,
                cover: URL.picture(cover, on: site.url + "/")?.absoluteString
            )
        }
    }

    struct List: Decodable {
        let mangas: [Comic]
        let hasMore: Bool
    }

    struct Details: Decodable {
        let manga: Comic
        let chapters: [Part]
    }

    struct Part: Decodable {
        let url: String
        let name: String
        let number: Double?
        /// In milliseconds, 0 when it is not known.
        let date: Double

        func chapter(of site: WebSite, title: String) -> Chapter {
            let digits = number.map { $0 == $0.rounded() && abs($0) < 1e9 ? String(Int($0)) : String($0) } ?? ""
            return Chapter(
                id: Self.id("\(site.id):\(url)"),
                number: digits,
                title: digits.isEmpty ? name : Self.rest(of: name, title: title),
                language: site.lang.lowercased(),
                date: date > 0 ? Date(timeIntervalSince1970: date / 1000) : nil,
                address: url
            )
        }

        /// Downloads are kept in a folder with this name, so it can't be the address itself.
        static func id(_ address: String) -> String {
            "web-" + SHA256.hash(data: Data(address.utf8)).prefix(16).map { String(format: "%02x", $0) }.joined()
        }

        /// "Naruto Chapter 12: Hujan" is chapter 12 with the name "Hujan".
        static func rest(of name: String, title: String) -> String {
            var text = name
            if !title.isEmpty, let place = text.range(of: title, options: .caseInsensitive) { text.removeSubrange(place) }
            text = text.trimmingCharacters(in: .whitespacesAndNewlines)
            let head = #"^[\s\-–—:|]*(?:vol(?:ume)?[\s.]*\d+[\s\-–—:|,]*)?(?:(?:chapter|chap|ch|bab|episode|ep|capítulo|capitulo|cap|bölüm|ตอนที่|الفصل|فصل)[\s.:#\-]*)?\d+(?:[.,\-]\d+)?(?![\p{L}\d])\.?\s*(?:bölüm\b)?[\s\-–—:|]*"#
            guard let place = text.range(of: head, options: [.regularExpression, .caseInsensitive]) else { return text }
            let rest = text[place.upperBound...].trimmingCharacters(in: .whitespaces)
            let isWrapped = rest.hasPrefix("(") && rest.hasSuffix(")") || rest.hasPrefix("[") && rest.hasSuffix("]")
            return isWrapped ? String(rest.dropFirst().dropLast()) : rest
        }
    }

    struct Page: Decodable {
        let url: String
        let referer: String
    }
}

/// The sites of the Android extensions that also work here.
@MainActor
@Observable
final class WebSites {
    static let shared = WebSites()
    nonisolated private static let address = "https://raw.githubusercontent.com/gazahyp/Yoruna/main/ios/Yoruna/Sources/sites.json"

    private struct ListInput: Encodable {
        let order: String
        let page: Int
        let query: String?
    }

    private struct MangaInput: Encodable {
        let url: String
        let title: String
    }

    private struct PagesInput: Encodable { let url: String }

    private struct AddressInput: Encodable {
        let url: String
        let isChapter: Bool
    }

    private(set) var all: [WebSite] = []
    @ObservationIgnored private let engine: WebEngine
    @ObservationIgnored private let store: UserDefaults
    @ObservationIgnored private let fresh: URL

    /// - Parameter fresh: where a newer list than the one in the app is kept.
    init(
        store: UserDefaults = .standard,
        fresh: URL = Files.root.appendingPathComponent("situs.json"),
        load: @escaping WebEngine.Loader = WebLoader.load
    ) {
        self.store = store
        self.fresh = fresh
        var text = Bundle.main.url(forResource: "sites", withExtension: "json")
            .flatMap { try? String(contentsOf: $0, encoding: .utf8) } ?? "[]"
        // Another version of the app brings its own list, which can be newer than the one that was kept
        if store.string(forKey: "sitesFor") == AppUpdate.installedVersion,
           let kept = try? String(contentsOf: fresh, encoding: .utf8), !Self.read(kept).isEmpty {
            text = kept
        }
        engine = WebEngine(sites: text, load: load)
        all = Self.read(text)
    }

    nonisolated static func read(_ text: String) -> [WebSite] {
        (try? JSONDecoder().decode([WebSite].self, from: Data(text.utf8))) ?? []
    }

    func site(_ id: String) -> WebSite? { all.first { $0.id == id } }
    func site(of manga: Manga) -> WebSite? { manga.siteID.flatMap { site($0) } }

    /// Sites move to other addresses all the time, so the list is looked up once a day. It holds nothing but data.
    func refresh() async {
        let last = store.object(forKey: "sitesTime") as? Date ?? .distantPast
        guard abs(last.timeIntervalSinceNow) > 24 * 3600, let url = URL(string: Self.address) else { return }
        guard let (data, response) = try? await URLSession.shared.data(from: url),
              (response as? HTTPURLResponse)?.statusCode == 200 else { return }
        let text = String(decoding: data, as: UTF8.self)
        let sites = Self.read(text)
        guard !sites.isEmpty, (try? data.write(to: fresh, options: .atomic)) != nil else { return }
        store.set(Date.now, forKey: "sitesTime")
        store.set(AppUpdate.installedVersion, forKey: "sitesFor")
        guard sites != all else { return }
        all = sites
        engine.use(sites: text)
    }

    /// - Parameter page: from 1.
    func list(_ site: WebSite, order: MangaOrder, text: String, page: Int) async throws -> (mangas: [Manga], hasMore: Bool) {
        let input = ListInput(order: order == .latest ? "latest" : "popular", page: page, query: text.isEmpty ? nil : text)
        let list: WebData.List = try await ask(site, "list", input)
        return (list.mangas.map { $0.manga(of: site) }, list.hasMore)
    }

    /// Everything about a comic, with its chapters from new to old.
    func open(_ manga: Manga) async throws -> (manga: Manga, chapters: [Chapter]) {
        let site = try source(of: manga)
        let details: WebData.Details = try await ask(site, "manga", MangaInput(url: manga.address, title: manga.title))
        var found = details.manga.manga(of: site)
        // Some sites only show the picture in the list
        found.cover = found.cover ?? manga.cover
        found.id = manga.id
        return (found, details.chapters.map { $0.chapter(of: site, title: found.title) })
    }

    func pages(of chapter: Chapter, in manga: Manga) async throws -> [URL] {
        let site = try source(of: manga)
        let pages: [WebData.Page] = try await ask(site, "pages", PagesInput(url: chapter.address ?? ""))
        return pages.compactMap { URL.picture($0.url, on: $0.referer) }
    }

    /// The page for a browser.
    func page(of manga: Manga, chapter: Chapter? = nil) async -> URL? {
        guard let site = site(of: manga) else { return nil }
        let input = AddressInput(url: chapter?.address ?? manga.address, isChapter: chapter != nil)
        let address: String? = try? await ask(site, "address", input)
        return URL(string: address ?? site.url)
    }

    private func source(of manga: Manga) throws -> WebSite {
        guard let site = site(of: manga) else { throw WebSiteError(kind: .missing) }
        return site
    }

    private func ask<Value: Decodable>(_ site: WebSite, _ action: String, _ input: some Encodable) async throws -> Value {
        do {
            return try await engine.call(site.id, action, input)
        } catch let error as WebSiteError {
            throw WebSiteError(kind: error.kind, detail: error.detail, site: site.name)
        }
    }
}
