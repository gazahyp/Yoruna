import Foundation
import Observation
import ZIPFoundation

enum LibraryError: LocalizedError {
    case noImages(String)

    var errorDescription: String? {
        switch self {
        case .noImages(let name): "\(name) tidak berisi gambar."
        }
    }
}

/// Saved comics, reading progress, imported files and downloads. Everything stays on the phone.
@MainActor
@Observable
final class Library {
    private(set) var entries: [String: LibraryEntry] = [:]
    private(set) var downloaded: Set<String> = []
    /// Share of the pages that is there, by chapter.
    private(set) var downloading: [String: Double] = [:]

    @ObservationIgnored private let file: URL
    @ObservationIgnored private var pendingSave: Task<Void, Never>?

    init(file: URL = Files.root.appendingPathComponent("koleksi.json")) {
        self.file = file
        if let data = try? Data(contentsOf: file),
           let saved = try? JSONDecoder().decode([LibraryEntry].self, from: data) {
            entries = Dictionary(saved.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        }
        let folders = (try? FileManager.default.contentsOfDirectory(atPath: Files.downloads.path)) ?? []
        downloaded = Set(folders.filter { !$0.hasSuffix(".part") })
    }

    var saved: [LibraryEntry] {
        entries.values.filter(\.isSaved).sorted {
            ($0.lastRead ?? .distantPast, $1.manga.title) > ($1.lastRead ?? .distantPast, $0.manga.title)
        }
    }

    var history: [LibraryEntry] {
        entries.values.filter { $0.lastRead != nil }.sorted { $0.lastRead! > $1.lastRead! }
    }

    func isSaved(_ manga: Manga) -> Bool { entries[manga.id]?.isSaved == true }

    func toggleSaved(_ manga: Manga) {
        change(manga) {
            $0.isSaved.toggle()
            $0.savedChange = .now
        }
    }

    func isRead(_ chapter: Chapter, of manga: Manga) -> Bool {
        entries[manga.id]?.readChapters.contains(chapter.id) == true
    }

    func setRead(_ isRead: Bool, _ chapter: Chapter, of manga: Manga) {
        change(manga) {
            if isRead { $0.readChapters.insert(chapter.id) } else { $0.readChapters.remove(chapter.id) }
            $0.readChanges = ($0.readChanges ?? [:]).merging([chapter.id: .now]) { _, new in new }
            $0.pages[chapter.id] = nil
        }
    }

    func page(of chapter: Chapter, in manga: Manga) -> Int { entries[manga.id]?.pages[chapter.id] ?? 0 }

    func remember(page: Int, of count: Int, chapter: Chapter, manga: Manga) {
        change(manga) {
            $0.lastChapter = chapter
            $0.lastRead = .now
            if page >= count - 1 {
                if $0.readChapters.insert(chapter.id).inserted {
                    $0.readChanges = ($0.readChanges ?? [:]).merging([chapter.id: .now]) { _, new in new }
                }
                $0.pages[chapter.id] = nil
            } else {
                $0.pages[chapter.id] = page
            }
        }
    }

    func forgetHistory(of entry: LibraryEntry) {
        change(entry.manga) {
            $0.lastRead = nil
            $0.lastChapter = nil
            $0.historyCleared = .now
        }
    }

    /// Removes an imported comic together with its files.
    func deleteLocal(_ manga: Manga) {
        guard manga.origin == .local else { return }
        try? FileManager.default.removeItem(at: Files.comics.appendingPathComponent(manga.id))
        entries[manga.id] = nil
        save()
    }

    private func change(_ manga: Manga, _ edit: (inout LibraryEntry) -> Void) {
        var entry = entries[manga.id] ?? LibraryEntry(manga: manga)
        entry.manga = manga
        edit(&entry)
        entries[manga.id] = entry
        save()
    }

    /// What other phones can use. Imported files are only on this one.
    var shared: [LibraryEntry] { entries.values.filter { $0.manga.origin != .local }.sorted { $0.id < $1.id } }

    /// Joins what another phone knows with what this one knows.
    func merge(_ others: [LibraryEntry]) {
        for other in others where other.manga.origin != .local {
            entries[other.id] = entries[other.id]?.merged(with: other) ?? other
        }
        save()
    }

    private func save() {
        pendingSave?.cancel()
        let values = Array(entries.values)
        pendingSave = Task { [file] in
            try? await Task.sleep(for: .milliseconds(300))
            guard !Task.isCancelled, let data = try? JSONEncoder().encode(values) else { return }
            try? data.write(to: file, options: .atomic)
        }
    }

    // MARK: Imported files

    func importFiles(_ urls: [URL]) async throws {
        for url in urls {
            let (series, number) = Files.split(fileName: url.lastPathComponent)
            let known = entries.values.first {
                $0.manga.origin == .local && $0.manga.title.caseInsensitiveCompare(series) == .orderedSame
            }
            var manga = known?.manga ?? Manga(id: UUID().uuidString, origin: .local, title: series)
            let chapter = Chapter(id: UUID().uuidString, number: number, date: .now)
            let folder = Files.comics.appendingPathComponent(manga.id).appendingPathComponent(chapter.id)
            let pages = try await Task.detached { try Self.unpack(url, to: folder) }.value
            if manga.cover == nil, let first = pages.first {
                manga.cover = String(first.path.dropFirst(Files.comics.path.count + 1))
            }
            change(manga) {
                $0.isSaved = true
                $0.localChapters.removeAll { $0.number == number }
                $0.localChapters.append(chapter)
                $0.localChapters.sort { $0.number.localizedStandardCompare($1.number) == .orderedAscending }
            }
        }
    }

    nonisolated private static func unpack(_ url: URL, to folder: URL) throws -> [URL] {
        let isScoped = url.startAccessingSecurityScopedResource()
        defer { if isScoped { url.stopAccessingSecurityScopedResource() } }
        let manager = FileManager.default
        try manager.createDirectory(at: folder, withIntermediateDirectories: true)
        do {
            let archive = try Archive(url: url, accessMode: .read)
            let images = archive
                .filter { $0.type == .file && Files.isImage($0.path) }
                .sorted { $0.path.localizedStandardCompare($1.path) == .orderedAscending }
            // Own names, so that no path from the archive can leave the folder
            for (index, entry) in images.enumerated() {
                let type = (entry.path as NSString).pathExtension.lowercased()
                let target = folder.appendingPathComponent(String(format: "%05d.%@", index, type))
                _ = try archive.extract(entry, to: target)
            }
            let pages = Files.images(in: folder)
            if pages.isEmpty { throw LibraryError.noImages(url.lastPathComponent) }
            return pages
        } catch {
            try? manager.removeItem(at: folder)
            throw error
        }
    }

    // MARK: Pages and downloads

    func pages(of chapter: Chapter, in manga: Manga, isSaving: Bool = false) async throws -> [URL] {
        if manga.origin == .local {
            return Files.images(in: Files.comics.appendingPathComponent(manga.id).appendingPathComponent(chapter.id))
        }
        if downloaded.contains(chapter.id) {
            return Files.images(in: Files.downloads.appendingPathComponent(chapter.id))
        }
        return switch manga.origin {
        case .web: try await WebSites.shared.pages(of: chapter, in: manga)
        default: try await MangaDex.shared.pages(of: chapter.id, isSaving: isSaving)
        }
    }

    func download(_ chapter: Chapter, of manga: Manga) {
        guard downloading[chapter.id] == nil, !downloaded.contains(chapter.id) else { return }
        downloading[chapter.id] = 0
        Task {
            defer { downloading[chapter.id] = nil }
            let manager = FileManager.default
            let part = Files.downloads.appendingPathComponent(chapter.id + ".part")
            do {
                try? manager.removeItem(at: part)
                try manager.createDirectory(at: part, withIntermediateDirectories: true)
                let pages = try await pages(of: chapter, in: manga)
                if pages.isEmpty { throw LibraryError.noImages(chapter.name) }
                for (index, page) in pages.enumerated() {
                    let data = try await ImageStore.shared.data(for: page)
                    // Some sites end the address of a picture with something else
                    let type = Files.isImage(page.lastPathComponent) ? page.pathExtension : "jpg"
                    try data.write(to: part.appendingPathComponent(String(format: "%05d.%@", index, type)))
                    downloading[chapter.id] = Double(index + 1) / Double(pages.count)
                }
                try manager.moveItem(at: part, to: Files.downloads.appendingPathComponent(chapter.id))
                downloaded.insert(chapter.id)
            } catch {
                try? manager.removeItem(at: part)
            }
        }
    }

    func deleteDownload(_ chapter: Chapter) {
        try? FileManager.default.removeItem(at: Files.downloads.appendingPathComponent(chapter.id))
        downloaded.remove(chapter.id)
    }
}
