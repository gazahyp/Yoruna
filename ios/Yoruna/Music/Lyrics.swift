import Foundation

struct LyricLine: Equatable {
    var text: String
    /// Only there when the lines know when they are sung.
    var time: Double?
}

/// The words of a song.
struct Lyrics: Equatable {
    let lines: [LyricLine]

    var isSynced: Bool { !lines.isEmpty && lines.allSatisfy { $0.time != nil } }

    /// The line that is sung at `position`, in seconds.
    func line(at position: Double) -> Int? {
        guard isSynced else { return nil }
        return lines.lastIndex { $0.time! <= position }
    }

    /// Reads the LRC format: every line starts with one or more times such as `[01:23.45]`.
    static func synced(_ text: String) -> Lyrics? {
        // A positive offset shows the words earlier
        let offset = groups(#"\[offset:\s*([+-]?\d+)\s*\]"#, in: text).first.flatMap { Double($0[0]) } ?? 0
        let stamp = #"\[(\d{1,3}):(\d{1,2}(?:[.:]\d{1,3})?)\]"#
        let lines = text.components(separatedBy: .newlines).flatMap { line -> [LyricLine] in
            let words = line
                .replacingOccurrences(of: stamp, with: "", options: .regularExpression)
                .trimmingCharacters(in: .whitespaces)
            return groups(stamp, in: line).map { parts in
                let seconds = Double(parts[1].replacingOccurrences(of: ":", with: ".")) ?? 0
                let time = (Double(parts[0]) ?? 0) * 60 + seconds - offset / 1000
                return LyricLine(text: words.isEmpty ? "♪" : words, time: max(0, time))
            }
        }
        return lines.isEmpty ? nil : Lyrics(lines: lines.sorted { $0.time! < $1.time! })
    }

    static func plain(_ text: String) -> Lyrics? {
        let lines = text.components(separatedBy: .newlines)
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
        return lines.isEmpty ? nil : Lyrics(lines: lines.map { LyricLine(text: $0) })
    }

    private static func groups(_ pattern: String, in text: String) -> [[String]] {
        guard let regex = try? NSRegularExpression(pattern: pattern, options: .caseInsensitive) else { return [] }
        return regex.matches(in: text, range: NSRange(text.startIndex..., in: text)).map { match in
            (1..<match.numberOfRanges).map { Range(match.range(at: $0), in: text).map { String(text[$0]) } ?? "" }
        }
    }
}

enum LyricsState: Equatable {
    case loading, missing, failed
    case ready(Lyrics)
}

/// Looks lyrics up at LRCLIB, a free and open collection. It learns the title and the artist, nothing else.
enum LyricsSource {
    struct Answer: Decodable {
        var duration: Double?
        var plainLyrics: String?
        var syncedLyrics: String?
    }

    /// Another recording of the song has its words at other times.
    private static let sameRecordingSeconds = 4.0

    static func find(_ track: MusicTrack) async throws -> Lyrics? {
        let title = cleanTitle(track.title)
        let artist = mainArtist(track.artist)
        let byName = try await search([
            URLQueryItem(name: "track_name", value: title),
            URLQueryItem(name: "artist_name", value: artist),
        ])
        if let lyrics = best(byName, duration: track.duration) { return lyrics }
        return best(try await search([URLQueryItem(name: "q", value: "\(title) \(artist)")]), duration: track.duration)
    }

    private static func search(_ query: [URLQueryItem]) async throws -> [Answer] {
        var parts = URLComponents(string: "https://lrclib.net/api/search")!
        parts.queryItems = query
        let (data, response) = try await URLSession.shared.data(from: parts.url!)
        guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw URLError(.badServerResponse) }
        return try JSONDecoder().decode([Answer].self, from: data)
    }

    static func cleanTitle(_ title: String) -> String {
        let extra = #"\s*[(\[][^)\]]*\b(official|video|audio|lyrics?|lirik|visuali[sz]er|remaster(ed)?|mv|m/v|hd|hq|4k|"# +
            #"feat\.?|ft\.?|live|performance)\b[^)\]]*[)\]]"#
        return without(extra, title)
    }

    static func mainArtist(_ artist: String) -> String {
        let first = without(#"\s*(,|&|•|\s(feat\.?|ft\.?|x|dan|and)\s).*"#, artist)
        return first.hasSuffix(" - Topic") ? String(first.dropLast(8)) : first
    }

    private static func without(_ pattern: String, _ text: String) -> String {
        let rest = text
            .replacingOccurrences(of: pattern, with: "", options: [.regularExpression, .caseInsensitive])
            .trimmingCharacters(in: .whitespaces)
        return rest.isEmpty ? text : rest
    }

    static func best(_ answers: [Answer], duration: Double) -> Lyrics? {
        func distance(_ answer: Answer) -> Double { abs((answer.duration ?? 0) - duration) }
        let nearest = answers.sorted { distance($0) < distance($1) }
        let synced = nearest
            .filter { duration <= 0 || distance($0) <= sameRecordingSeconds }
            .lazy.compactMap { $0.syncedLyrics.flatMap(Lyrics.synced) }.first
        return synced ?? nearest.lazy.compactMap { $0.plainLyrics.flatMap(Lyrics.plain) }.first
    }
}

/// When the music stops by itself.
enum SleepTimer: Equatable {
    case after(minutes: Int, end: Date)
    case endOfSong(title: String)

    /// Seconds until the music has to stop, 0 for now, or nil when that isn't near yet.
    func stopsIn(_ track: MusicTrack?, now: Date = .now) -> Double? {
        switch self {
        case .after(_, let end):
            return now >= end ? 0 : nil
        case .endOfSong(let title):
            guard let track else { return nil }
            if track.title != title { return 0 }
            guard track.duration > 0, track.isPlaying else { return nil }
            let left = track.duration - track.position
            // Just before the end, or a repeated song would start again
            return left <= 3 ? max(0, left - 0.3) : nil
        }
    }

    static func minutesLeft(until end: Date, now: Date = .now) -> Int {
        max(1, Int((end.timeIntervalSince(now) / 60).rounded(.up)))
    }
}
