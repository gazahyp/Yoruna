import Foundation

struct Manga: Codable, Identifiable, Hashable {
    enum Origin: String, Codable { case mangaDex, local }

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
}

struct Chapter: Codable, Identifiable, Hashable {
    var id: String
    var number: String
    var title = ""
    var language = ""
    var group = ""
    var date: Date?

    var name: String {
        let head = number.isEmpty ? "Bab tunggal" : "Bab \(number)"
        return title.isEmpty ? head : "\(head): \(title)"
    }
}

struct LibraryEntry: Codable, Identifiable {
    var manga: Manga
    var isSaved = false
    var readChapters: Set<String> = []
    /// Page the reader stopped at, by chapter.
    var pages: [String: Int] = [:]
    var lastChapter: Chapter?
    var lastRead: Date?
    /// Only for imported comics.
    var localChapters: [Chapter] = []

    var id: String { manga.id }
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
        let pattern = #"^(.*?)[\s\-,#]*(?:\b(?:chapter|chap|ch|bab|vol|volume|v|c)\b?\.?\s*)?(\d+(?:\.\d+)?)\s*(?:[\(\[].*)?$"#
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
