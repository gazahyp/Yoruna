import Foundation

/// Translates with Google Translate. It gets the text of the page, without cookies or anything about the user.
enum OnlineTranslator {
    private static let address = "https://translate.googleapis.com/translate_a/t?client=gtx&format=text"
    private static let mostLetters = 3000

    private static let session: URLSession = {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.httpCookieStorage = nil
        configuration.httpShouldSetCookies = false
        configuration.urlCache = nil
        configuration.timeoutIntervalForRequest = 15
        // The name of the app is nobody's business
        configuration.httpAdditionalHeaders = ["User-Agent": "Mozilla/5.0"]
        return URLSession(configuration: configuration)
    }()

    /// All bubbles of a page go in one request, which is much faster than one by one.
    static func translate(_ texts: [String], from: String, to target: String) async throws -> [String] {
        var answers: [String] = []
        for part in split(texts) { answers += try await send(part, from: from, to: target) }
        // A busy server gives some of the texts back as they were. Those work the next time.
        let same = texts.indices.filter { isUntouched(texts[$0], answers[$0]) }
        guard !same.isEmpty else { return answers }
        let again = try await send(same.map { texts[$0] }, from: from, to: target)
        for (index, answer) in zip(same, again) { answers[index] = answer }
        return answers
    }

    private static func send(_ texts: [String], from: String, to target: String) async throws -> [String] {
        guard let url = URL(string: "\(address)&sl=\(code(from))&tl=\(code(target))") else { throw URLError(.badURL) }
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("application/x-www-form-urlencoded; charset=utf-8", forHTTPHeaderField: "Content-Type")
        request.httpBody = Data(form(texts).utf8)
        let (data, response) = try await session.data(for: request)
        guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw URLError(.badServerResponse) }
        let answers = try parse(data)
        guard answers.count == texts.count else { throw URLError(.cannotParseResponse) }
        return answers
    }

    static func form(_ texts: [String]) -> String {
        let plain = CharacterSet(charactersIn: "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~")
        return texts.map { "q=" + ($0.addingPercentEncoding(withAllowedCharacters: plain) ?? "") }.joined(separator: "&")
    }

    /// Names and short cries can be the same in both languages, a sentence is not.
    static func isUntouched(_ text: String, _ answer: String) -> Bool {
        func bare(_ text: String) -> String { text.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() }
        return text.filter(\.isLetter).count > 3 && bare(text) == bare(answer)
    }

    static func code(_ language: String) -> String {
        switch language.lowercased() {
        case "": "auto"
        case "zh", "zh-hans", "zh-cn", "zh-ro": "zh-CN"
        case "zh-hk", "zh-tw", "zh-hant": "zh-TW"
        default: String(language.lowercased().prefix { $0 != "-" })
        }
    }

    static func split(_ texts: [String]) -> [[String]] {
        var parts: [[String]] = []
        var letters = 0
        for text in texts {
            if parts.isEmpty || letters + text.count > mostLetters {
                parts.append([])
                letters = 0
            }
            parts[parts.count - 1].append(text)
            letters += text.count
        }
        return parts
    }

    /// An answer is a list of texts, or of texts with their language.
    static func parse(_ answer: Data) throws -> [String] {
        guard let list = try JSONSerialization.jsonObject(with: answer) as? [Any] else { throw URLError(.cannotParseResponse) }
        return try list.map { item in
            if let text = item as? String { return text }
            if let text = (item as? [Any])?.first as? String { return text }
            throw URLError(.cannotParseResponse)
        }
    }
}
