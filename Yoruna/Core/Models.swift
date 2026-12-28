import Foundation

struct Manga: Codable, Identifiable, Hashable {
    /// `web` is one of the sites in `WebSites`.
    enum Origin: String, Codable { case mangaDex, local, web }

    var id: String
    var origin: Origin
    var title: String
    var author = ""
    var summary = ""
    var status = ""
    var tags: [String] = []
    /// A web address, or a path below the comics folder for imported files.
    var cover: String?

    var coverURL: URL? {
        guard let cover else { return nil }
        return origin == .local ? Files.comics.appendingPathComponent(cover) : URL(string: cover)
    }

    static func webID(site: String, address: String) -> String { "web:\(site):\(address)" }

    private var webParts: [Substring] { origin == .web ? id.split(separator: ":", maxSplits: 2) : [] }
    /// Which site a comic of `web` is from.
    var siteID: String? { webParts.count == 3 ? String(webParts[1]) : nil }
    /// Where a comic of `web` is on its site.
    var address: String { webParts.count == 3 ? String(webParts[2]) : "" }
}

struct Chapter: Codable, Identifiable, Hashable {
    var id: String
    var number: String
    var title = ""
    var language = ""
    var group = ""
    var date: Date?
    /// Where it is on its site, only for comics of `web`.
    var address: String?

    var name: String {
        if number.isEmpty, !title.isEmpty, address != nil { return title }
        let head = number.isEmpty ? "Bab tunggal" : "Bab \(number)"
        return title.isEmpty ? head : "\(head): \(title)"
    }
}

struct LibraryEntry: Codable, Identifiable, Equatable {
    var manga: Manga
    var isSaved = false
    var readChapters: Set<String> = []
    /// Page the reader stopped at, by chapter.
    var pages: [String: Int] = [:]
    var lastChapter: Chapter?
    var lastRead: Date?
    /// Only for imported comics.
    var localChapters: [Chapter] = []
    /// Tell which phone has the last word.
    var savedChange: Date?
    var historyCleared: Date?
    /// When a chapter was marked as read or unread by hand or by reading, by chapter.
    var readChanges: [String: Date]?

    var id: String { manga.id }

    func merged(with other: LibraryEntry) -> LibraryEntry {
        let isOlder = (lastRead ?? .distantPast) < (other.lastRead ?? .distantPast)
        let (newest, oldest) = isOlder ? (other, self) : (self, other)
        var result = newest
        if let change = [savedChange, other.savedChange].compactMap({ $0 }).max() {
            result.isSaved = savedChange == change ? isSaved : other.isSaved
            result.savedChange = change
        } else {
            result.isSaved = isSaved || other.isSaved
        }
        let changes = (readChanges ?? [:]).merging(other.readChanges ?? [:]) { max($0, $1) }
        result.readChapters = readChapters.union(other.readChapters).filter { chapter in
            guard let change = changes[chapter] else { return true }
            return (readChanges?[chapter] == change ? self : other).readChapters.contains(chapter)
        }
        result.readChanges = changes.isEmpty ? nil : changes
        result.pages = newest.pages.merging(oldest.pages.filter { !result.readChapters.contains($0.key) }) { new, _ in new }
        result.historyCleared = [historyCleared, other.historyCleared].compactMap { $0 }.max()
        if let cleared = result.historyCleared, let read = result.lastRead, read <= cleared {
            result.lastRead = nil
            result.lastChapter = nil
        }
        return result
    }
}

enum Files {
    static let root: URL = make(FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0])
    static let comics: URL = make(root.appendingPathComponent("Komik", isDirectory: true))
    static let downloads: URL = make(root.appendingPathComponent("Unduhan", isDirectory: true))

    private static func make(_ url: URL) -> URL {
        try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        return url
    }

    static func images(in folder: URL) -> [URL] {
        let files = FileManager.default.enumerator(at: folder, includingPropertiesForKeys: nil)?
            .compactMap { $0 as? URL } ?? []
        return files
            .filter { isImage($0.lastPathComponent) }
            .sorted { $0.path.localizedStandardCompare($1.path) == .orderedAscending }
    }

    static func isImage(_ name: String) -> Bool {
        let file = (name as NSString).lastPathComponent
        let types = ["jpg", "jpeg", "png", "webp", "gif", "heic", "avif", "bmp"]
        return !file.hasPrefix(".") && !name.contains("__MACOSX") && types.contains((file as NSString).pathExtension.lowercased())
    }

    /// "One Piece - Chapter 012.cbz" is chapter 12 of "One Piece".
    static func split(fileName: String) -> (series: String, number: String) {
        let base = (fileName as NSString).deletingPathExtension.replacingOccurrences(of: "_", with: " ")
        let pattern = #"^(.*?)[\s\-,#]*(?:\b(?:chapter|chap|ch|bab|vol|volume|v|c)\.?\s*)?(\d+(?:\.\d+)?)\s*(?:[\(\[].*)?$"#
        guard
            let regex = try? NSRegularExpression(pattern: pattern, options: .caseInsensitive),
            let match = regex.firstMatch(in: base, range: NSRange(base.startIndex..., in: base)),
            let series = Range(match.range(at: 1), in: base),
            let number = Range(match.range(at: 2), in: base)
        else { return (base.trimmingCharacters(in: .whitespaces), "") }
        let name = base[series].trimmingCharacters(in: CharacterSet(charactersIn: " -,#"))
        guard !name.isEmpty else { return (base.trimmingCharacters(in: .whitespaces), "") }
        let value = Double(base[number]) ?? 0
        return (name, value == value.rounded() ? String(Int(value)) : String(value))
    }
}
