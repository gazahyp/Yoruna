import CoreGraphics
import Foundation

/// A piece of text on a page, in pixels from the top left.
struct TextRegion: Equatable {
    var frame: CGRect
    var text: String
    /// Size of its letters.
    var lineHeight: CGFloat
    /// The speech bubble around it, if there is one.
    var bubble: Bubble? = nil
    /// The lines that were joined to this text.
    var lines: [TextRegion] = []
    /// How sure the reader of the text is, up to 1.
    var confidence: Float = 1

    var box: Box { Box(frame) }

    static func == (one: TextRegion, other: TextRegion) -> Bool {
        one.frame == other.frame && one.text == other.text && one.lineHeight == other.lineHeight && one.bubble === other.bubble
    }

    /// A column of letters from top to bottom, as in Japanese comics.
    var isVertical: Bool { frame.height > frame.width * 1.5 && text.filter { !$0.isWhitespace }.count > 1 }

    /// Room around the letters that is covered together with them, without touching the text in `others`.
    func margin(among others: [TextRegion]) -> CGFloat {
        let room = others.filter { $0 != self }.map { distance(to: $0) / 2 }.min() ?? .greatestFiniteMagnitude
        return min(min(max(lineHeight * 0.3, 3), 24), room)
    }

    private func distance(to other: TextRegion) -> CGFloat {
        let across = max(frame.minX - other.frame.maxX, other.frame.minX - frame.maxX)
        let down = max(frame.minY - other.frame.maxY, other.frame.minY - frame.maxY)
        return max(across, down, 0)
    }

    func touches(_ other: TextRegion) -> Bool {
        frame.minX < other.frame.maxX && other.frame.minX < frame.maxX
            && frame.minY < other.frame.maxY && other.frame.minY < frame.maxY
    }

    /// Whether one text would hide the other.
    private func overlaps(_ other: TextRegion) -> Bool {
        (bubble == nil || other.bubble == nil || bubble === other.bubble) && touches(other)
    }

    private func isNear(_ other: TextRegion) -> Bool {
        let isSameBubble = bubble != nil && bubble === other.bubble
        // The outline between two bubbles counts more than how close their texts are
        if bubble != nil, other.bubble != nil, !isSameBubble { return false }
        let letters = min(lineHeight, other.lineHeight)
        guard max(lineHeight, other.lineHeight) <= letters * (isSameBubble ? 2.5 : 1.8) else { return false }
        // Lines are further apart than the words next to each other, which can be of another bubble
        let gap = letters * (isSameBubble ? 1.5 : 0.7)
        let lineGap = letters * (isSameBubble ? 2 : 1)
        return frame.minX - gap < other.frame.maxX && other.frame.minX - gap < frame.maxX
            && frame.minY - lineGap < other.frame.maxY && other.frame.minY - lineGap < frame.maxY
    }

    /// Whether most of this is inside of `other`, which has more text.
    func isRepeated(by other: TextRegion) -> Bool {
        guard other != self, other.text.count >= text.count, touches(other) else { return false }
        // Of two readings that are just as long only one goes
        if other.text.count == text.count, !isAfter(other) { return false }
        let shared = frame.intersection(other.frame)
        return shared.width * shared.height * 2 > frame.width * frame.height
    }

    private func isAfter(_ other: TextRegion) -> Bool {
        (frame.minY, frame.minX, frame.maxY, frame.maxX) > (other.frame.minY, other.frame.minX, other.frame.maxY, other.frame.maxX)
    }

    /// Whether `other` is the line before or after this one, or a part of the same line.
    private func isStacked(with other: TextRegion, isColumns: Bool) -> Bool {
        let letters = max(lineHeight, other.lineHeight)
        let sharedWidth = min(frame.maxX, other.frame.maxX) - max(frame.minX, other.frame.minX)
        let sharedHeight = min(frame.maxY, other.frame.maxY) - max(frame.minY, other.frame.minY)
        let isBelow = sharedWidth > min(frame.width, other.frame.width) * 0.5 && sharedHeight > -letters * 1.4
        let isBeside = sharedHeight > min(frame.height, other.frame.height) * 0.5
            && sharedWidth > -letters * (isColumns ? 1.4 : 0.7)
        return isBelow || isBeside
    }

    /// Whether this is a small note next to `word` that tells how to say it.
    private func isReading(of word: TextRegion) -> Bool {
        guard lineHeight <= word.lineHeight * 0.65 else { return false }
        let gap = word.lineHeight / 2
        let place = word.frame
        if place.height > place.width {
            return frame.minX >= place.midX && frame.minX - place.maxX < gap
                && frame.minY >= place.minY - gap && frame.maxY <= place.maxY + gap
        }
        return frame.maxY <= place.midY && place.minY - frame.maxY < gap
            && frame.minX >= place.minX - gap && frame.maxX <= place.maxX + gap
    }
}

// MARK: Lines that belong together

extension TextRegion {
    /// Joins the pieces of one speech bubble, so that a sentence is translated as a whole.
    static func merge(_ regions: [TextRegion], isRightToLeft: Bool) -> [TextRegion] {
        func distance(_ group: [TextRegion], _ region: TextRegion) -> CGFloat {
            group.map { $0.distance(to: region) }.min() ?? 0
        }
        var groups: [[TextRegion]] = []
        for region in regions.filter({ $0.bubble != nil }) + regions.filter({ $0.bubble == nil }) {
            var near = groups.indices.filter { index in groups[index].contains { $0.isNear(region) } }
            // A piece between two bubbles must not join them
            let bubbles = near.compactMap { index in groups[index].compactMap(\.bubble).first }.map { ObjectIdentifier($0) }
            if Set(bubbles).count > 1,
               let closest = near.min(by: { distance(groups[$0], region) < distance(groups[$1], region) }) {
                near = [closest]
            }
            let joined = near.flatMap { groups[$0] } + [region]
            groups = groups.indices.filter { !near.contains($0) }.map { groups[$0] } + [joined]
        }
        // Bubbles can reach into each other. Those are joined as a whole, so that their lines don't get mixed up.
        var bubbles = groups.map { join($0, isRightToLeft: isRightToLeft) }
        while let (first, second) = overlap(in: bubbles) {
            let later = bubbles.remove(at: second)
            bubbles[first] = join([bubbles[first], later], isRightToLeft: isRightToLeft)
        }
        return bubbles.sorted { $0.frame.minY < $1.frame.minY }
    }

    /// Bubbles that run into each other are one area with a text in each. Every text gets its own piece, so that it is
    /// written in its own place.
    static func split(_ region: TextRegion, isRightToLeft: Bool) -> [TextRegion] {
        guard region.bubble != nil, region.lines.count > 1 else { return [region] }
        let isColumns = isRightToLeft && region.lines.filter(\.isVertical).count * 2 >= region.lines.count
        var groups: [[TextRegion]] = []
        for line in region.lines {
            let same = groups.indices.filter { index in
                groups[index].contains { $0.isStacked(with: line, isColumns: isColumns) }
            }
            let joined = same.flatMap { groups[$0] } + [line]
            groups = groups.indices.filter { !same.contains($0) }.map { groups[$0] } + [joined]
        }
        guard groups.count > 1 else { return [region] }
        var pieces = groups.map { join($0, isRightToLeft: isRightToLeft) }
        // Texts that reach into each other are one after all
        while let (first, second) = overlap(in: pieces) {
            let later = pieces.remove(at: second)
            pieces[first] = join(pieces[first].lines + later.lines, isRightToLeft: isRightToLeft)
        }
        return pieces.sorted { isColumns ? $0.frame.maxX > $1.frame.maxX : $0.frame.minY < $1.frame.minY }
    }

    /// The first two regions that would hide each other, the later one second.
    private static func overlap(in regions: [TextRegion]) -> (Int, Int)? {
        for second in regions.indices {
            for first in 0..<second where regions[first].overlaps(regions[second]) { return (first, second) }
        }
        return nil
    }

    private static func join(_ parts: [TextRegion], isRightToLeft: Bool) -> TextRegion {
        let withText = parts.filter { !$0.text.isEmpty }
        let isColumns = isRightToLeft && withText.filter(\.isVertical).count * 2 >= withText.count
        let sorted = isColumns ? withText.sorted { $0.frame.maxX > $1.frame.maxX } : inRows(withText)
        return TextRegion(
            frame: parts.dropFirst().reduce(parts[0].frame) { $0.union($1.frame) },
            text: sorted.map(\.text).joined(separator: "\n"),
            lineHeight: parts.map(\.lineHeight).reduce(0, +) / CGFloat(parts.count),
            bubble: parts.compactMap(\.bubble).first,
            lines: parts.flatMap { $0.lines.isEmpty ? [$0] : $0.lines }
        )
    }

    /// From top to bottom, and from left to right for pieces at the same height, even when one is a bit lower.
    private static func inRows(_ parts: [TextRegion]) -> [TextRegion] {
        var rows: [[TextRegion]] = []
        for part in parts.sorted(by: { $0.frame.minY < $1.frame.minY }) {
            let isSameRow = rows.last.map { row in
                row.allSatisfy { other in
                    let shared = min(part.frame.maxY, other.frame.maxY) - max(part.frame.minY, other.frame.minY)
                    return shared > min(part.frame.height, other.frame.height) / 2
                        && (part.frame.minX >= other.frame.maxX || part.frame.maxX <= other.frame.minX)
                }
            } ?? false
            if isSameRow { rows[rows.count - 1].append(part) } else { rows.append([part]) }
        }
        return rows.flatMap { row in row.sorted { $0.frame.minX < $1.frame.minX } }
    }

    /// Empties the small kana that tell how to say the characters next to them. They would be read as extra words in
    /// the middle of a sentence.
    static func withoutReadings(_ lines: [TextRegion]) -> [TextRegion] {
        lines.map { line in
            let letters = line.text.filter(\.isLetter)
            let isKana = !letters.isEmpty && letters.unicodeScalars.allSatisfy { (0x3040...0x30FF).contains($0.value) }
            guard isKana, let word = lines.first(where: { $0 != line && line.isReading(of: $0) }) else { return line }
            var empty = line
            empty.text = ""
            empty.lineHeight = word.lineHeight
            empty.bubble = word.bubble
            return empty
        }
    }
}

// MARK: Text that is ready for a translator

extension TextRegion {
    /// One sentence out of the lines of a bubble. Words that were cut at a line end are put back together.
    static func clean(_ text: String, hasSpaces: Bool) -> String {
        // Three dots are read as a colon, which stands at the end of a sentence in no Asian comic
        let dots = #"[.:]*(\.:|:\.)[.:]*|(?<=[^\x00-\u024F]):(?=\s*$)"#
        guard hasSpaces else { return text.replacing(pattern: #"\s+"#, with: "").replacing(pattern: dots, with: "...") }
        return text
            .replacing(pattern: #"(\p{L})-\s*\n\s*"#, with: "$1")
            .replacingOccurrences(of: "|", with: "")
            // Hand lettering makes these look like numbers in the middle of a word, as in "4OU" and "G0T"
            .replacing(pattern: #"(?<=\p{Lu}{2})4(?!\d)|(?<![\d\p{L}])4(?=OU\b|OUR\b|EAH\b|ES\b|EP\b)"#, with: "Y")
            .replacing(pattern: #"(?<=\p{Lu})0(?=\p{Lu})|(?<=\p{Lu}{2})0(?![\d\p{L}])"#, with: "O")
            .replacing(pattern: dots, with: "...")
            .replacing(pattern: #"\s+"#, with: " ")
            .trimmingCharacters(in: .whitespaces)
    }

    /// Comics are often written in capitals only, which translators take for names and leave as they are.
    static func lowerCapitals(_ text: String) -> String {
        let letters = text.filter(\.isLetter)
        guard letters.count >= 4, Double(letters.filter(\.isUppercase).count) >= Double(letters.count) * 0.8 else { return text }
        var isStart = true
        var sentence = ""
        for letter in text.lowercased() {
            sentence += isStart ? letter.uppercased() : String(letter)
            if letter.isLetter { isStart = false }
            if ".!?".contains(letter) { isStart = true }
        }
        return sentence
            .replacing(pattern: #"\bi\b"#, with: "I")
            .replacing(pattern: #"\b\p{L}+(?=-(san|kun|chan|sama|senpai|sensei|ssi)\b)"#) { found in
                found[0].prefix(1).uppercased() + found[0].dropFirst()
            }
    }

    /// Spanish sentences start with marks that are read as letters, as in "iHOLA!" and "żQUÉ?".
    static func openMarks(_ text: String) -> String {
        text
            .replacing(pattern: #"(?<!\p{L}\p{L})[żŻžŽ](?=\p{L})|(?<!\p{L})é(?=\p{Lu}{2})"#, with: "¿")
            .replacing(pattern: #"(?<!\p{L})[iİıl](?=[¿\p{Lu}])"#, with: "¡")
    }

    /// Whether this is only the website of the translators.
    static func isAddress(_ text: String) -> Bool {
        text.count < 50 && text.hasMatch(of: #"^\W*(\w{1,2}\s+)?\S*\w\.(com|net|org|online|io|xyz|gg|site)\b\S*$"#)
    }
}

extension String {
    /// `$1` in `text` stands for the first group of `pattern`.
    func replacing(pattern: String, ignoringCase: Bool = false, with text: String) -> String {
        replacingOccurrences(of: pattern, with: text, options: Self.options(ignoringCase))
    }

    /// `change` gets the match and its groups.
    func replacing(pattern: String, ignoringCase: Bool = false, _ change: ([String]) -> String) -> String {
        let options: NSRegularExpression.Options = ignoringCase ? .caseInsensitive : []
        guard let expression = try? NSRegularExpression(pattern: pattern, options: options) else { return self }
        let source = self as NSString
        var result = ""
        var end = 0
        for match in expression.matches(in: self, options: [], range: NSRange(location: 0, length: source.length)) {
            result += source.substring(with: NSRange(location: end, length: match.range.location - end))
            result += change((0..<match.numberOfRanges).map { index in
                let range = match.range(at: index)
                return range.location == NSNotFound ? "" : source.substring(with: range)
            })
            end = match.range.location + match.range.length
        }
        return result + source.substring(from: end)
    }

    func hasMatch(of pattern: String, ignoringCase: Bool = false) -> Bool {
        range(of: pattern, options: Self.options(ignoringCase)) != nil
    }

    private static func options(_ ignoringCase: Bool) -> String.CompareOptions {
        ignoringCase ? [.regularExpression, .caseInsensitive] : [.regularExpression]
    }
}
