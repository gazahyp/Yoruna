import Foundation
import Observation
import SwiftUI
import UniformTypeIdentifiers

/// The library as one file, such as in iCloud Drive or Google Drive, that several phones share.
struct SyncFile: Codable, Equatable, FileDocument {
    static let readableContentTypes: [UTType] = [.json]

    var app = "Yoruna iPhone"
    var version = 1
    var entries: [LibraryEntry]
    /// Comics of the sites. Apart from the others, because phones with an older version do not know them.
    var web: [LibraryEntry]?

    init(entries: [LibraryEntry]) {
        self.entries = entries.filter { $0.manga.origin != .web }
        let sites = entries.filter { $0.manga.origin == .web }
        web = sites.isEmpty ? nil : sites
    }

    init(data: Data) throws {
        self = try JSONDecoder().decode(SyncFile.self, from: data)
        if app != "Yoruna iPhone" { throw CocoaError(.fileReadCorruptFile) }
    }

    init(configuration: ReadConfiguration) throws {
        try self.init(data: configuration.file.regularFileContents ?? Data())
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: try JSONEncoder().encode(self))
    }
}

/// Joins the library with the shared file, and writes back what the file did not know yet.
@MainActor
@Observable
final class LibrarySync {
    private(set) var isRunning = false
    private(set) var hasFailed = false
    private(set) var lastTime: Date?
    /// The place of the file, in a form that still works after the app was closed.
    private(set) var bookmark: Data?

    @ObservationIgnored private let library: Library
    @ObservationIgnored private let store: UserDefaults

    init(library: Library, store: UserDefaults = .standard) {
        self.library = library
        self.store = store
        bookmark = store.data(forKey: "syncFile")
        lastTime = store.object(forKey: "syncTime") as? Date
    }

    var isOn: Bool { bookmark != nil }

    func use(_ url: URL) async {
        let isScoped = url.startAccessingSecurityScopedResource()
        defer { if isScoped { url.stopAccessingSecurityScopedResource() } }
        guard let place = try? url.bookmarkData() else {
            hasFailed = true
            return
        }
        bookmark = place
        store.set(place, forKey: "syncFile")
        await run()
    }

    func stop() {
        bookmark = nil
        lastTime = nil
        hasFailed = false
        store.removeObject(forKey: "syncFile")
        store.removeObject(forKey: "syncTime")
    }

    func runWhenOld() async {
        if let lastTime, lastTime.timeIntervalSinceNow > -300 { return }
        await run()
    }

    func run() async {
        guard let bookmark, !isRunning else { return }
        isRunning = true
        defer { isRunning = false }
        // Goes on for a moment when the app is left
        let extra = UIApplication.shared.beginBackgroundTask()
        defer { UIApplication.shared.endBackgroundTask(extra) }
        do {
            var isStale = false
            let url = try URL(resolvingBookmarkData: bookmark, bookmarkDataIsStale: &isStale)
            let isScoped = url.startAccessingSecurityScopedResource()
            defer { if isScoped { url.stopAccessingSecurityScopedResource() } }
            let found = try await Task.detached { try Self.read(url) }.value
            library.merge(found.entries + (found.web ?? []))
            let merged = SyncFile(entries: library.shared)
            if merged != found { try await Task.detached { try Self.write(merged, to: url) }.value }
            if isStale, let fresh = try? url.bookmarkData() {
                self.bookmark = fresh
                store.set(fresh, forKey: "syncFile")
            }
            hasFailed = false
            lastTime = .now
            store.set(lastTime, forKey: "syncTime")
        } catch {
            hasFailed = true
        }
    }

    /// The coordinator fetches the newest file from the cloud first.
    nonisolated private static func read(_ url: URL) throws -> SyncFile {
        var result: Result<SyncFile, Error>?
        var problem: NSError?
        NSFileCoordinator().coordinate(readingItemAt: url, error: &problem) { place in
            result = Result { try SyncFile(data: Data(contentsOf: place)) }
        }
        if let problem { throw problem }
        guard let answer = result else { throw CocoaError(.fileReadUnknown) }
        return try answer.get()
    }

    nonisolated private static func write(_ file: SyncFile, to url: URL) throws {
        let data = try JSONEncoder().encode(file)
        var result: Result<Void, Error>?
        var problem: NSError?
        NSFileCoordinator().coordinate(writingItemAt: url, options: .forReplacing, error: &problem) { place in
            result = Result { try data.write(to: place, options: .atomic) }
        }
        if let problem { throw problem }
        try result?.get()
    }
}
