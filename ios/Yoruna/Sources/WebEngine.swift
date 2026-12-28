import Foundation
import JavaScriptCore

/// What `engine.js` asks for, and what it gets.
struct WebRequest: Decodable {
    let url: String
    let method: String
    let headers: [String: String]
    let body: String?
}

struct WebAnswer: Encodable, Equatable {
    var status = 0
    var url = ""
    var headers: [String: String] = [:]
    var body = ""
    /// Set when there was no answer at all.
    var error: String?
}

/// Why a site could not be read.
struct WebSiteError: LocalizedError, Equatable {
    /// The words that `engine.js` uses.
    enum Kind: String {
        case http, browser, login, locked, changed, offline, missing
    }

    var kind: Kind
    var detail = ""
    var site = ""

    /// Whether it can help to open the page of the site and come back.
    var isHelpedByVisit: Bool { [.browser, .login, .http].contains(kind) }

    var errorDescription: String? {
        let name = site.isEmpty ? "Situs ini" : site
        return switch kind {
        case .http: "\(name) menjawab dengan kode \(detail). Situsnya mungkin sedang gangguan."
        case .browser: "\(name) mau memastikan kamu bukan robot. Buka situsnya, tunggu sampai halamannya tampil, lalu kembali ke sini."
        case .login: "Yang ini hanya untuk anggota \(name). Buka situsnya dan masuk dengan akunmu."
        case .locked: "\(name) mengunci halamannya, jadi tidak bisa dibaca di sini."
        case .changed: "\(name) tidak menjawab seperti biasanya. Coba lagi nanti atau pakai sumber lain."
        case .offline: "Tidak bisa terhubung ke \(name). Cek koneksimu, atau ganti DNS di tab Lainnya."
        case .missing: "Sumber komik ini sudah tidak ada di Yoruna."
        }
    }
}

/// Runs `engine.js`, which knows how each site is built. The script only sees what this class gives it: it has no
/// files, no network and nothing about the user, and it asks for pages with `nativeFetch`.
final class WebEngine: @unchecked Sendable {
    typealias Loader = @Sendable (WebRequest) async -> WebAnswer
    private typealias Kind = WebSiteError.Kind

    private struct Reply<Value: Decodable>: Decodable {
        struct Failure: Decodable {
            let kind: String
            let detail: String
        }

        let value: Value?
        let error: Failure?
    }

    /// Everything below is only touched here.
    private let queue = DispatchQueue(label: "id.yoruna.engine", qos: .userInitiated)
    private let script: URL?
    private let load: Loader
    private var sites: String
    private var context: JSContext?
    private var waiting: [Int: CheckedContinuation<String, Error>] = [:]
    private var lastID = 0

    /// - Parameter sites: the text of `sites.json`.
    init(
        sites: String,
        script: URL? = Bundle.main.url(forResource: "engine", withExtension: "js"),
        load: @escaping Loader = WebLoader.load
    ) {
        self.sites = sites
        self.script = script
        self.load = load
    }

    /// Uses another list of sites from now on.
    func use(sites: String) {
        queue.async {
            self.sites = sites
            guard let context = self.context else { return }
            _ = self.yoruna(in: context)?.invokeMethod("start", withArguments: [sites])
        }
    }

    func call<Value: Decodable>(_ site: String, _ action: String, _ input: some Encodable) async throws -> Value {
        let input = String(decoding: try JSONEncoder().encode(input), as: UTF8.self)
        let text = try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<String, Error>) in
            queue.async { self.start(site, action, input, continuation) }
        }
        try Task.checkCancellation()
        let reply = try JSONDecoder().decode(Reply<Value>.self, from: Data(text.utf8))
        if let value = reply.value { return value }
        throw WebSiteError(kind: Kind(rawValue: reply.error?.kind ?? "") ?? .changed, detail: reply.error?.detail ?? "")
    }

    private func start(
        _ site: String, _ action: String, _ input: String, _ continuation: CheckedContinuation<String, Error>
    ) {
        guard let context = context ?? open(), let yoruna = yoruna(in: context) else {
            continuation.resume(throwing: WebSiteError(kind: .changed))
            return
        }
        lastID += 1
        let id = lastID
        waiting[id] = continuation
        context.exception = nil
        _ = yoruna.invokeMethod("call", withArguments: [id, site, action, input])
        if let problem = context.exception {
            waiting.removeValue(forKey: id)?.resume(throwing: WebSiteError(kind: .changed, detail: problem.toString() ?? ""))
        }
    }

    private func yoruna(in context: JSContext) -> JSValue? {
        guard let value = context.objectForKeyedSubscript("Yoruna"), value.isObject else { return nil }
        return value
    }

    private func open() -> JSContext? {
        guard let script, let source = try? String(contentsOf: script, encoding: .utf8), let made = JSContext() else { return nil }
        let fetch: @convention(block) (Int, String) -> Void = { [weak self] id, request in self?.fetch(id, request) }
        let done: @convention(block) (Int, String) -> Void = { [weak self] id, reply in
            self?.waiting.removeValue(forKey: id)?.resume(returning: reply)
        }
        made.setObject(fetch, forKeyedSubscript: "nativeFetch" as NSString)
        made.setObject(done, forKeyedSubscript: "nativeDone" as NSString)
        made.evaluateScript(source, withSourceURL: script)
        _ = yoruna(in: made)?.invokeMethod("start", withArguments: [sites])
        context = made
        return made
    }

    private func fetch(_ id: Int, _ text: String) {
        Task { [load] in
            let answer: WebAnswer
            if let request = try? JSONDecoder().decode(WebRequest.self, from: Data(text.utf8)) {
                answer = await load(request)
            } else {
                answer = WebAnswer(error: "request")
            }
            let reply = String(decoding: (try? JSONEncoder().encode(answer)) ?? Data(#"{"error":"answer"}"#.utf8), as: UTF8.self)
            self.queue.async {
                guard let context = self.context else { return }
                _ = self.yoruna(in: context)?.invokeMethod("answered", withArguments: [id, reply])
            }
        }
    }
}

/// Gets pages the way Safari on this phone does, since many sites only know browsers.
enum WebLoader {
    /// The cookies stay valid only for the same name, so the page that the user opens by hand uses it too.
    static let agent: String = {
        let system = ProcessInfo.processInfo.operatingSystemVersion
        let version = "\(system.majorVersion).\(system.minorVersion)"
        // Safari itself has said 18.6 for the system since iOS 26
        let named = system.majorVersion > 18 ? "18_6" : version.replacingOccurrences(of: ".", with: "_")
        return "Mozilla/5.0 (iPhone; CPU iPhone OS \(named) like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) "
            + "Version/\(version) Mobile/15E148 Safari/604.1"
    }()

    private static let session: URLSession = {
        let configuration = URLSessionConfiguration.default
        configuration.timeoutIntervalForRequest = 25
        configuration.httpMaximumConnectionsPerHost = 4
        configuration.httpAdditionalHeaders = ["User-Agent": agent, "Accept-Language": "id,en;q=0.8"]
        return URLSession(configuration: configuration)
    }()

    @Sendable static func load(_ wanted: WebRequest) async -> WebAnswer {
        guard let url = secure(wanted.url) else { return WebAnswer(error: "address") }
        var request = URLRequest(url: url)
        request.httpMethod = wanted.method
        for (name, value) in wanted.headers { request.setValue(value, forHTTPHeaderField: name) }
        request.httpBody = wanted.body.map { Data($0.utf8) }
        do {
            let (data, response) = try await session.data(for: request)
            guard let response = response as? HTTPURLResponse else { return WebAnswer(error: "answer") }
            return WebAnswer(
                status: response.statusCode,
                url: response.url?.absoluteString ?? wanted.url,
                body: text(data, encoding: response.textEncodingName)
            )
        } catch {
            return WebAnswer(error: String((error as? URLError)?.errorCode ?? 0))
        }
    }

    /// iOS only opens encrypted addresses, and the sites have those too.
    static func secure(_ address: String) -> URL? {
        let isPlain = address.lowercased().hasPrefix("http://")
        return URL(string: isPlain ? "https://" + address.dropFirst(7) : address)
    }

    static func text(_ data: Data, encoding name: String?) -> String {
        if let name, !["utf-8", "utf8"].contains(name.lowercased()) {
            let known = CFStringConvertIANACharSetNameToEncoding(name as CFString)
            if known != kCFStringEncodingInvalidId {
                let encoding = String.Encoding(rawValue: CFStringConvertEncodingToNSStringEncoding(known))
                if let text = String(data: data, encoding: encoding) { return text }
            }
        }
        return String(decoding: data, as: UTF8.self)
    }
}

extension URL {
    /// A picture together with the page that shows it, which is kept behind "#". Many sites refuse a picture when
    /// nobody says which page it is for.
    static func picture(_ address: String, on page: String) -> URL? {
        guard let url = WebLoader.secure(address), var parts = URLComponents(url: url, resolvingAgainstBaseURL: true) else { return nil }
        parts.fragment = page
        return parts.url
    }

    /// The request for a picture, with the page of `picture(_:on:)` when there is one.
    var pictureRequest: URLRequest {
        guard var parts = URLComponents(url: self, resolvingAgainstBaseURL: true),
              let page = parts.fragment, page.hasPrefix("http") else { return URLRequest(url: self) }
        parts.fragment = nil
        var request = URLRequest(url: parts.url ?? self)
        request.setValue(page, forHTTPHeaderField: "Referer")
        request.setValue(WebLoader.agent, forHTTPHeaderField: "User-Agent")
        request.setValue("image/webp,image/avif,image/png,image/jpeg,image/*;q=0.8,*/*;q=0.5", forHTTPHeaderField: "Accept")
        return request
    }
}
