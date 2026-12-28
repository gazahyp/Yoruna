import Foundation

enum SourceError: LocalizedError {
    case server(Int)
    case tooManyRequests

    var errorDescription: String? {
        switch self {
        case .server(let code): "Server MangaDex menjawab dengan kode \(code)."
        case .tooManyRequests: "Terlalu banyak permintaan. Tunggu sebentar, lalu coba lagi."
        }
    }
}

enum MangaOrder: String, CaseIterable, Identifiable {
    case popular = "followedCount", latest = "latestUploadedChapter", rating

    var id: String { rawValue }

    var name: String {
        switch self {
        case .popular: "Populer"
        case .latest: "Terbaru"
        case .rating: "Nilai tertinggi"
        }
    }
}

/// The public interface of mangadex.org.
struct MangaDex {
    static let shared = MangaDex()
    static let pageSize = 30

    private let api = URL(string: "https://api.mangadex.org")!

    func search(_ text: String, order: MangaOrder, language: String, offset: Int) async throws -> [Manga] {
        var query = [
            URLQueryItem(name: "limit", value: String(Self.pageSize)),
            URLQueryItem(name: "offset", value: String(offset)),
            URLQueryItem(name: "includes[]", value: "cover_art"),
            URLQueryItem(name: "includes[]", value: "author"),
            URLQueryItem(name: "contentRating[]", value: "safe"),
            URLQueryItem(name: "contentRating[]", value: "suggestive"),
            URLQueryItem(name: "availableTranslatedLanguage[]", value: language),
            URLQueryItem(name: "hasAvailableChapters", value: "true"),
        ]
        if text.isEmpty {
            query.append(URLQueryItem(name: "order[\(order.rawValue)]", value: "desc"))
        } else {
            query.append(URLQueryItem(name: "title", value: text))
            query.append(URLQueryItem(name: "order[relevance]", value: "desc"))
        }
        let list: ListResponse<MangaData> = try await get("manga", query)
        return list.data.map { $0.manga(language: language) }
    }

    /// Popular comics about the same things. Few comics share three subjects, so it goes on with one when needed.
    func similar(to manga: Manga, language: String) async throws -> [Manga] {
        let answer: ItemResponse<MangaData> = try await get("manga/\(manga.id)", [])
        let subjects = answer.data.subjects
        var found: [Manga] = []
        for count in subjects.count > 1 ? [3, 1] : [1] where found.count < 5 && !subjects.isEmpty {
            let list: ListResponse<MangaData> = try await get("manga", [
                URLQueryItem(name: "limit", value: "20"),
                URLQueryItem(name: "includes[]", value: "cover_art"),
                URLQueryItem(name: "includes[]", value: "author"),
                URLQueryItem(name: "contentRating[]", value: "safe"),
                URLQueryItem(name: "contentRating[]", value: "suggestive"),
                URLQueryItem(name: "availableTranslatedLanguage[]", value: language),
                URLQueryItem(name: "hasAvailableChapters", value: "true"),
                URLQueryItem(name: "order[followedCount]", value: "desc"),
            ] + subjects.prefix(count).map { URLQueryItem(name: "includedTags[]", value: $0) })
            let known = Set(found.map(\.id) + [manga.id])
            found += list.data.filter { !known.contains($0.id) }.map { $0.manga(language: language) }
        }
        return found
    }

    func chapters(of id: String, language: String) async throws -> [Chapter] {
        var result: [Chapter] = []
        while true {
            let list: ListResponse<ChapterData> = try await get("manga/\(id)/feed", [
                URLQueryItem(name: "limit", value: "500"),
                URLQueryItem(name: "offset", value: String(result.count)),
                URLQueryItem(name: "translatedLanguage[]", value: language),
                URLQueryItem(name: "includes[]", value: "scanlation_group"),
                URLQueryItem(name: "includeExternalUrl", value: "0"),
                URLQueryItem(name: "contentRating[]", value: "safe"),
                URLQueryItem(name: "contentRating[]", value: "suggestive"),
                URLQueryItem(name: "order[chapter]", value: "desc"),
            ])
            result += list.data.map(\.chapter)
            if list.data.isEmpty || result.count >= list.total ?? 0 { return result }
        }
    }

    /// The languages, out of `codes`, that this comic can be read in.
    func languages(of id: String, among codes: [String]) async throws -> [String] {
        let list: ListResponse<ChapterData> = try await get("manga/\(id)/feed", codes.map {
            URLQueryItem(name: "translatedLanguage[]", value: $0)
        } + [
            URLQueryItem(name: "limit", value: "500"),
            URLQueryItem(name: "includeExternalUrl", value: "0"),
            URLQueryItem(name: "contentRating[]", value: "safe"),
            URLQueryItem(name: "contentRating[]", value: "suggestive"),
        ])
        return Array(Set(list.data.map(\.attributes.translatedLanguage)))
    }

    /// `isSaving` asks for the smaller pictures that MangaDex keeps for slow connections.
    func pages(of chapterID: String, isSaving: Bool = false) async throws -> [URL] {
        let home: AtHome = try await get("at-home/server/\(chapterID)", [])
        return home.pages(isSaving: isSaving)
    }

    private func get<T: Decodable>(_ path: String, _ query: [URLQueryItem]) async throws -> T {
        var parts = URLComponents(url: api.appendingPathComponent(path), resolvingAgainstBaseURL: false)!
        if !query.isEmpty { parts.queryItems = query }
        var request = URLRequest(url: parts.url!)
        request.setValue("Yoruna/1.0 (iOS)", forHTTPHeaderField: "User-Agent")
        request.timeoutInterval = 25
        let (data, response) = try await URLSession.shared.data(for: request)
        let code = (response as? HTTPURLResponse)?.statusCode ?? 0
        if code == 429 { throw SourceError.tooManyRequests }
        guard code == 200 else { throw SourceError.server(code) }
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        return try decoder.decode(T.self, from: data)
    }
}

struct ListResponse<T: Decodable>: Decodable {
    let data: [T]
    let total: Int?
}

struct ItemResponse<T: Decodable>: Decodable {
    let data: T
}

struct Relationship: Decodable {
    struct Attributes: Decodable {
        let name: String?
        let fileName: String?
    }

    let type: String
    let attributes: Attributes?
}

struct MangaData: Decodable {
    struct Tag: Decodable {
        struct Attributes: Decodable {
            let name: Localized
            /// "theme", "genre", "format" or "content".
            let group: String?
        }

        let id: String?
        let attributes: Attributes
    }

    struct Attributes: Decodable {
        let title: Localized
        let altTitles: [Localized]?
        let description: Localized?
        let status: String?
        let tags: [Tag]?
    }

    let id: String
    let attributes: Attributes
    let relationships: [Relationship]

    /// The tags that tell what the story is about. A theme, such as time travel, says more than a genre does.
    var subjects: [String] {
        let tags = attributes.tags ?? []
        return ["theme", "genre"].flatMap { group in
            tags.filter { $0.attributes.group == group }.compactMap(\.id)
        }
    }

    func manga(language: String) -> Manga {
        let title = attributes.title["en"]
            ?? attributes.altTitles?.compactMap { $0["en"] }.first
            ?? attributes.title.any ?? "Tanpa judul"
        let file = relationships.first { $0.type == "cover_art" }?.attributes?.fileName
        let status = switch attributes.status {
        case "ongoing": "Berjalan"
        case "completed": "Tamat"
        case "hiatus": "Hiatus"
        case "cancelled": "Dihentikan"
        default: ""
        }
        return Manga(
            id: id,
            origin: .mangaDex,
            title: title,
            author: relationships.first { $0.type == "author" }?.attributes?.name ?? "",
            summary: Self.plain(
                attributes.description?[language] ?? attributes.description?["en"] ?? attributes.description?.any ?? ""
            ),
            status: status,
            tags: attributes.tags?.compactMap { $0.attributes.name["en"] } ?? [],
            cover: file.map { "https://uploads.mangadex.org/covers/\(id)/\($0).512.jpg" }
        )
    }

    /// Leaves out the list of links below the first line and the marks of the formatting.
    static func plain(_ text: String) -> String {
        let story = text.replacingOccurrences(of: "\r", with: "").components(separatedBy: "\n---").first ?? text
        return story
            .replacingOccurrences(of: #"\[([^\]]*)\]\([^)]*\)"#, with: "$1", options: .regularExpression)
            .replacingOccurrences(of: "**", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

/// Text by language. The server sends an empty list instead of an object when there is none.
struct Localized: Decodable {
    let values: [String: String]

    init(from decoder: Decoder) throws {
        values = (try? decoder.singleValueContainer().decode([String: String].self)) ?? [:]
    }

    subscript(language: String) -> String? { values[language] }
    var any: String? { values.sorted { $0.key < $1.key }.first?.value }
}

struct ChapterData: Decodable {
    struct Attributes: Decodable {
        let chapter: String?
        let title: String?
        let translatedLanguage: String
        let readableAt: Date?
    }

    let id: String
    let attributes: Attributes
    let relationships: [Relationship]

    var chapter: Chapter {
        Chapter(
            id: id,
            number: attributes.chapter ?? "",
            title: attributes.title ?? "",
            language: attributes.translatedLanguage,
            group: relationships.first { $0.type == "scanlation_group" }?.attributes?.name ?? "",
            date: attributes.readableAt
        )
    }
}

struct AtHome: Decodable {
    struct Files: Decodable {
        let hash: String
        let data: [String]
        let dataSaver: [String]?
    }

    let baseUrl: String
    let chapter: Files

    func pages(isSaving: Bool) -> [URL] {
        if isSaving, let small = chapter.dataSaver, small.count == chapter.data.count {
            return small.compactMap { URL(string: "\(baseUrl)/data-saver/\(chapter.hash)/\($0)") }
        }
        return chapter.data.compactMap { URL(string: "\(baseUrl)/data/\(chapter.hash)/\($0)") }
    }
}
