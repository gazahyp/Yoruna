import NaturalLanguage
import Observation
import SwiftUI
import Translation

/// Changes a page before it is shown, or returns nil to keep it as it is.
typealias PageDecorator = @MainActor (UIImage, URL) async -> UIImage?

/// Writes the translation over the text of a page. The text is always read on the phone. Translating it happens
/// online, or on the phone when the user wants that.
@MainActor
@Observable
final class PageTranslator {
    /// Everything that makes a page look different.
    struct Options: Equatable {
        var engine: TranslateEngine
        /// Empty when it is not known.
        var from: String
        var to: String
        var textSize: TranslateTextSize

        var name: String { "\(engine.rawValue) \(from) \(to) \(textSize.rawValue)" }
    }

    struct Pair: Equatable {
        var from: String
        var to: String
    }

    private struct Job {
        let id = UUID()
        let pair: Pair
        let texts: [String]
        let reply: CheckedContinuation<[String], Error>
    }

    private final class Result {
        /// Nil for a page without anything to translate.
        let image: UIImage?
        init(_ image: UIImage?) { self.image = image }
    }

    /// iOS 17 has no translator that apps can use.
    static var hasPhoneEngine: Bool {
        if #available(iOS 18, *) { true } else { false }
    }

    private static let mostPages = 2
    /// One very long strip at a time, because it takes a lot of memory.
    private static let longStrip = 14_000_000

    private(set) var pair: Pair?
    /// Whether a page on the screen is waiting for its translation.
    var isBusy: Bool { visible > 0 }
    /// There is no connection or the language was not downloaded, for example. Stays until the reader switches
    /// translation on again.
    private(set) var hasFailed = false

    private var visible = 0
    @ObservationIgnored private var working: Set<String> = []
    @ObservationIgnored private var jobs: [Job] = []
    @ObservationIgnored private let done = NSCache<NSString, Result>()

    init() { done.totalCostLimit = 120 << 20 }

    /// "pt-br" and "pt" are the same for a reader.
    static func isSame(_ language: String, _ other: String) -> Bool { base(language) == base(other) }

    private static func base(_ language: String) -> String { String(language.lowercased().prefix { $0 != "-" }) }

    /// The name that iOS has for a language of MangaDex.
    static func systemName(_ language: String) -> String {
        switch language.lowercased() {
        case "zh", "zh-ro", "zh-hans": "zh-Hans"
        case "zh-hk", "zh-hant": "zh-Hant"
        case "pt-br": "pt-BR"
        case "": ""
        default: base(language)
        }
    }

    func reset() {
        hasFailed = false
        pair = nil
        fail(jobs, with: CancellationError())
    }

    /// - Parameter isAhead: the page is not on the screen yet, so it leaves room for the one that is.
    func translated(_ image: UIImage, url: URL, options: Options, isAhead: Bool = false) async -> UIImage? {
        guard !hasFailed, let picture = image.cgImage else { return nil }
        let key = "\(options.name)|\(picture.width)|\(url.absoluteString)"
        if let known = done.object(forKey: key as NSString) { return known.image }
        if !isAhead { visible += 1 }
        defer { if !isAhead { visible -= 1 } }
        do {
            let isLong = picture.width * picture.height > Self.longStrip
            // Someone may be busy with this page already
            while working.count >= Self.mostPages || working.contains(key) || (isLong && !working.isEmpty)
                || (isAhead && (visible > 0 || !working.isEmpty)) {
                try await Task.sleep(for: .milliseconds(50))
            }
            try Task.checkCancellation()
            guard !hasFailed else { return nil }
            if let known = done.object(forKey: key as NSString) { return known.image }
            working.insert(key)
            defer { working.remove(key) }

            let result = try await render(picture, options: options)
            done.setObject(Result(result), forKey: key as NSString, cost: result == nil ? 1 : picture.width * picture.height * 4)
            return result
        } catch {
            let isCancelled = error is CancellationError || (error as? URLError)?.code == .cancelled || Task.isCancelled
            if !isCancelled, !isAhead { hasFailed = true }
            return nil
        }
    }

    private func render(_ picture: CGImage, options: Options) async throws -> UIImage? {
        let language = Self.base(options.from)
        let sentences = try await Task.detached(priority: .userInitiated) {
            try PageText.sentences(in: picture, language: language)
        }.value
        let regions = sentences.flatMap { $0 }
        guard !regions.isEmpty else { return nil }
        let from = options.from.isEmpty ? Self.detect(regions) : options.from
        guard !Self.isSame(from, options.to) else { return nil }

        let translations = try await translateAll(sentences, from: from, options: options)
        let texts = zip(regions, translations).filter { region, text in
            !text.isEmpty && text.caseInsensitiveCompare(region.text) != .orderedSame
        }
        guard !texts.isEmpty else { return nil }
        let scale = options.textSize.scale
        return await Task.detached(priority: .userInitiated) {
            PageText.write(texts.map { ($0, $1) }, among: regions, scale: scale, on: picture).map { UIImage(cgImage: $0) }
        }.value
    }

    /// Translations for all pieces of the `sentences`, in the same order.
    private func translateAll(_ sentences: [[TextRegion]], from: String, options: Options) async throws -> [String] {
        let isSpanish = Self.base(from) == "es"
        func text(of region: TextRegion) -> String {
            TextRegion.lowerCapitals(isSpanish ? TextRegion.openMarks(region.text) : region.text)
        }

        // A sentence that goes on in the next bubble is translated with it, one line for each
        let texts = sentences.map { pieces in pieces.map { text(of: $0) }.joined(separator: "\n") }
        let answers = try await translate(texts, from: from, options: options).map { answer in
            answer.trimmingCharacters(in: .whitespacesAndNewlines).components(separatedBy: "\n")
        }
        let mixedUp = sentences.indices.filter { sentences[$0].count > 1 && sentences[$0].count != answers[$0].count }
        var apart: [String] = []
        if !mixedUp.isEmpty {
            let pieces = mixedUp.flatMap { sentences[$0] }
            apart = try await translate(pieces.map { text(of: $0) }, from: from, options: options)
        }
        var result: [String] = []
        for (index, pieces) in sentences.enumerated() {
            let lines: [String]
            if mixedUp.contains(index) {
                lines = Array(apart.prefix(pieces.count))
                apart.removeFirst(pieces.count)
            } else {
                lines = pieces.count == 1 ? [answers[index].joined(separator: " ")] : answers[index]
            }
            for (piece, line) in zip(pieces, lines) { result.append(Wording.polish(piece.text, line, to: options.to)) }
        }
        return result
    }

    private func translate(_ texts: [String], from: String, options: Options) async throws -> [String] {
        if options.engine == .phone {
            guard !from.isEmpty else { return texts }
            return try await ask(texts, pair: Pair(from: Self.systemName(from), to: Self.systemName(options.to)))
        }
        do {
            return try await OnlineTranslator.translate(texts, from: from, to: options.to)
        } catch {
            // Mobile connections drop now and then
            try Task.checkCancellation()
            try await Task.sleep(for: .seconds(1))
            return try await OnlineTranslator.translate(texts, from: from, to: options.to)
        }
    }

    private static func detect(_ regions: [TextRegion]) -> String {
        let text = regions.map { TextRegion.lowerCapitals($0.text) }.joined(separator: "\n")
        return NLLanguageRecognizer.dominantLanguage(for: text)?.rawValue ?? ""
    }

    // MARK: The translator of iOS, which only lives in a view

    private func ask(_ texts: [String], pair: Pair) async throws -> [String] {
        try await withCheckedThrowingContinuation { reply in
            jobs.append(Job(pair: pair, texts: texts, reply: reply))
            self.pair = pair
        }
    }

    /// Answers the pages that need `pair` until the view goes away or another language is needed.
    func work(_ pair: Pair, translate: ([String]) async throws -> [String]) async {
        while !Task.isCancelled {
            guard let index = jobs.firstIndex(where: { $0.pair == pair }) else {
                try? await Task.sleep(for: .milliseconds(100))
                continue
            }
            let job = jobs[index]
            do {
                let answers = try await translate(job.texts)
                finish(job) { $0.resume(returning: answers) }
            } catch {
                finish(job) { $0.resume(throwing: Task.isCancelled ? CancellationError() : error) }
            }
        }
    }

    /// A job can also end because the reader was closed, and must be answered once only.
    private func finish(_ job: Job, _ answer: (CheckedContinuation<[String], Error>) -> Void) {
        guard let index = jobs.firstIndex(where: { $0.id == job.id }) else { return }
        answer(jobs.remove(at: index).reply)
    }

    private func fail(_ failed: [Job], with error: Error) {
        for job in failed { finish(job) { $0.resume(throwing: error) } }
    }
}

extension View {
    @ViewBuilder func translates(with translator: PageTranslator) -> some View {
        if #available(iOS 18, *) {
            modifier(TranslationHost(translator: translator))
        } else {
            self
        }
    }
}

@available(iOS 18, *)
private struct TranslationHost: ViewModifier {
    let translator: PageTranslator
    @State private var configuration: TranslationSession.Configuration?

    func body(content: Content) -> some View {
        content
            .onChange(of: translator.pair, initial: true) { _, pair in
                configuration = pair.map {
                    TranslationSession.Configuration(
                        source: Locale.Language(identifier: $0.from), target: Locale.Language(identifier: $0.to)
                    )
                }
            }
            .translationTask(configuration) { session in
                guard let pair = translator.pair else { return }
                await translator.work(pair) { texts in
                    let requests = texts.enumerated().map { index, text in
                        TranslationSession.Request(sourceText: text, clientIdentifier: String(index))
                    }
                    var answers = texts
                    for answer in try await session.translations(from: requests) {
                        if let index = answer.clientIdentifier.flatMap({ Int($0) }) { answers[index] = answer.targetText }
                    }
                    return answers
                }
            }
            .onDisappear { translator.reset() }
    }
}
