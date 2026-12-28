import Foundation

/// What readers of a comic recommend, by votes on anilist.co. Only the comic is sent there.
struct Recommendations {
    struct Title: Equatable {
        let id: Int
        /// The first one is worth a search.
        let names: [String]

        func fits(_ data: MangaData) -> Bool {
            if let known = data.attributes.links?["al"] { return known == String(id) }
            let own = Set(names.map(Recommendations.plain))
            return data.names.contains { own.contains(Recommendations.plain($0)) }
        }
    }

    static let shared = Recommendations()

    private static let fields = "id type format isAdult title { romaji english native } synonyms"
    private static let votes =
        "recommendations(sort: RATING_DESC, perPage: 20) { nodes { rating mediaRecommendation { \(fields) } } }"

    /// The most recommended comic first, or nothing when anilist.co does not know this one.
    func find(for data: MangaData) async throws -> [Title] {
        let id = data.attributes.links?["al"].flatMap { Int($0) }
        let search = data.attributes.title["en"] ?? data.attributes.title.any ?? ""
        guard id != nil || !search.isEmpty else { return [] }
        let filter = id == nil ? "search: $search" : "id: $id"
        let kind = id == nil ? "$search: String" : "$id: Int"
        let question = Question(
            query: "query (\(kind)) { Page(perPage: 8) { media(\(filter), type: MANGA) { \(Self.fields) \(Self.votes) } } }",
            variables: .init(id: id, search: id == nil ? search : nil)
        )
        var request = URLRequest(url: URL(string: "https://graphql.anilist.co")!)
        request.httpMethod = "POST"
        request.httpBody = try JSONEncoder().encode(question)
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        request.timeoutInterval = 10
        let (body, response) = try await URLSession.shared.data(for: request)
        let code = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard code == 200 else { throw SourceError.server(code) }
        return Self.choose(try JSONDecoder().decode(Answer.self, from: body), id: id, names: data.names)
    }

    /// The search also finds novels and comics that only look alike.
    static func choose(_ answer: Answer, id: Int?, names: [String]) -> [Title] {
        let own = Set(names.map(plain))
        let fitting = answer.data.page.media.filter { media in
            if let id { return media.id == id }
            return media.names.contains { own.contains(plain($0)) }
        }
        let media = fitting.first { $0.format != "NOVEL" } ?? fitting.first
        let votes = (media?.recommendations?.nodes ?? []).compactMap { $0 }
        return votes
            .filter { ($0.rating ?? 0) > 0 }
            .sorted { ($0.rating ?? 0) > ($1.rating ?? 0) }
            .compactMap { $0.mediaRecommendation }
            .filter { $0.type == "MANGA" && $0.format != "NOVEL" && $0.isAdult != true && !$0.names.isEmpty }
            .map { Title(id: $0.id, names: $0.names) }
    }

    /// Only what counts when two spellings of a name are compared.
    static func plain(_ name: String) -> String {
        name.lowercased().filter { $0.isLetter || $0.isNumber }
    }

    private struct Question: Encodable {
        struct Variables: Encodable {
            let id: Int?
            let search: String?
        }

        let query: String
        let variables: Variables
    }

    struct Answer: Decodable {
        struct Body: Decodable {
            let page: Page
            enum CodingKeys: String, CodingKey { case page = "Page" }
        }

        struct Page: Decodable { let media: [Media] }

        struct Media: Decodable {
            struct Title: Decodable {
                let romaji: String?
                let english: String?
                let native: String?
            }

            let id: Int
            let type: String?
            let format: String?
            let isAdult: Bool?
            let title: Title
            let synonyms: [String?]?
            let recommendations: Votes?

            var names: [String] {
                let main = [title.english, title.romaji, title.native].compactMap { $0 }
                return main + (synonyms ?? []).compactMap { $0 }
            }
        }

        struct Votes: Decodable { let nodes: [Vote?]? }

        struct Vote: Decodable {
            let rating: Int?
            let mediaRecommendation: Media?
        }

        let data: Body
    }
}
