import NaturalLanguage
import Observation
import SwiftUI
import Translation

/// Changes a page before it is shown, or returns nil to keep it as it is.
typealias PageDecorator = @MainActor (UIImage, URL) async -> UIImage?

/// Writes the translation over the text of a page. iOS translates on the phone and downloads a language once.
@MainActor
@Observable
final class PageTranslator {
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
    static var isAvailable: Bool {
        if #available(iOS 18, *) { true } else { false }
    }

    private(set) var pair: Pair?
    private(set) var isBusy = false
    /// The language was not downloaded, for example. Stays until the reader switches translation on again.
    private(set) var hasFailed = false

    @ObservationIgnored private var jobs: [Job] = []
    @ObservationIgnored private let done = NSCache<NSString, Result>()

    init() { done.totalCostLimit = 120 << 20 }

    /// "pt-br" and "pt" are the same for a reader.
    static func isSame(_ language: String, _ other: String) -> Bool { base(language) == base(other) }

    private static func base(_ language: String) -> String { String(language.lowercased().prefix { $0 != "-" }) }

    /// The name that iOS has for a language of MangaDex.
    static func systemName(_ language: String) -> String {
        switch language.lowercased() {
        case "zh", "zh-ro": "zh-Hans"
        case "zh-hk": "zh-Hant"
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

    func translated(_ image: UIImage, url: URL, from language: String, to target: String) async -> UIImage? {
        guard !hasFailed, let picture = image.cgImage else { return nil }
        let key = "\(target)|\(picture.width)|\(url.absoluteString)" as NSString
        if let known = done.object(forKey: key) { return known.image }
        do {
            // One page at a time, because a long strip takes a lot of memory
            while isBusy { try await Task.sleep(for: .milliseconds(100)) }
            try Task.checkCancellation()
            guard !hasFailed else { return nil }
            isBusy = true
            defer { isBusy = false }
            if let known = done.object(forKey: key) { return known.image }

            let base = Self.base(language)
            let regions = try await Task.detached(priority: .userInitiated) {
                try PageText.find(in: picture, language: base)
            }.value
            let from = Self.systemName(language.isEmpty ? Self.detect(regions) : language)
            guard !regions.isEmpty, !from.isEmpty, !Self.isSame(from, target) else {
                done.setObject(Result(nil), forKey: key)
                return nil
            }
            let asked = regions.map { TextRegion.lowerCapitals($0.text) }
            let answers = try await ask(asked, pair: Pair(from: from, to: Self.systemName(target)))
            let texts = zip(regions, answers).filter { region, answer in
                !answer.isEmpty && answer.caseInsensitiveCompare(region.text) != .orderedSame
            }
            let result = await Task.detached(priority: .userInitiated) {
                PageText.write(texts.map { ($0, $1) }, on: picture).map { UIImage(cgImage: $0) }
            }.value
            done.setObject(Result(result), forKey: key, cost: picture.width * picture.height * 4)
            return result
        } catch is CancellationError {
            return nil
        } catch {
            hasFailed = true
            return nil
        }
    }

    private static func detect(_ regions: [TextRegion]) -> String {
        NLLanguageRecognizer.dominantLanguage(for: regions.map(\.text).joined(separator: "\n"))?.rawValue ?? ""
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
