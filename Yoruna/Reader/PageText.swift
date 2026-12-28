import UIKit
import Vision

/// A piece of text on a page, in pixels from the top left.
struct TextRegion: Equatable {
    var frame: CGRect
    var text: String
    /// Size of its letters.
    var lineHeight: CGFloat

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

    /// Whether one text would hide the other.
    private func overlaps(_ other: TextRegion) -> Bool { frame.intersects(other.frame) }

    private func isNear(_ other: TextRegion) -> Bool {
        let letters = min(lineHeight, other.lineHeight)
        let isSameSize = max(lineHeight, other.lineHeight) <= min(lineHeight, other.lineHeight) * 1.8
        // Lines are further apart than the words next to each other, which can be of another bubble
        return isSameSize && frame.insetBy(dx: -letters * 0.7, dy: -letters).intersects(other.frame)
    }

    /// Joins the pieces of one speech bubble, so that a sentence is translated as a whole.
    static func merge(_ regions: [TextRegion], isRightToLeft: Bool) -> [TextRegion] {
        var groups: [[TextRegion]] = []
        for region in regions {
            let near = groups.filter { $0.contains { $0.isNear(region) } }
            groups.removeAll { $0.contains { $0.isNear(region) } }
            groups.append(near.flatMap { $0 } + [region])
        }
        // Bubbles can reach into each other. Those are joined as a whole, so that their lines don't get mixed up.
        var bubbles = groups.map { join($0, isRightToLeft: isRightToLeft) }
        while let (first, second) = overlap(in: bubbles) {
            let later = bubbles.remove(at: second)
            bubbles[first] = join([bubbles[first], later], isRightToLeft: isRightToLeft)
        }
        return bubbles.sorted { $0.frame.minY < $1.frame.minY }
    }

    /// The first two regions that would hide each other, the later one second.
    private static func overlap(in regions: [TextRegion]) -> (Int, Int)? {
        for second in regions.indices {
            for first in 0..<second where regions[first].overlaps(regions[second]) { return (first, second) }
        }
        return nil
    }

    private static func join(_ parts: [TextRegion], isRightToLeft: Bool) -> TextRegion {
        let isColumns = isRightToLeft && parts.filter(\.isVertical).count * 2 >= parts.count
        let sorted = parts.sorted {
            isColumns
                ? $0.frame.maxX > $1.frame.maxX
                : ($0.frame.minY, $0.frame.minX) < ($1.frame.minY, $1.frame.minX)
        }
        return TextRegion(
            frame: parts.dropFirst().reduce(parts[0].frame) { $0.union($1.frame) },
            text: sorted.map(\.text).joined(separator: "\n"),
            lineHeight: parts.map(\.lineHeight).reduce(0, +) / CGFloat(parts.count)
        )
    }

    /// One sentence out of the lines of a bubble. Words that were cut at a line end are put back together.
    static func clean(_ text: String, hasSpaces: Bool) -> String {
        guard hasSpaces else { return text.replacingOccurrences(of: #"\s+"#, with: "", options: .regularExpression) }
        return text
            .replacingOccurrences(of: #"(\p{L})-\s*\n\s*"#, with: "$1", options: .regularExpression)
            .replacingOccurrences(of: #"\s+"#, with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespaces)
    }

    /// Comics are often written in capitals only, which translators take for names and leave as they are.
    static func lowerCapitals(_ text: String) -> String {
        let letters = text.filter(\.isLetter)
        guard letters.count >= 4, Double(letters.filter(\.isUppercase).count) >= Double(letters.count) * 0.8 else { return text }
        var isStart = true
        let sentence = text.lowercased().map { letter -> String in
            defer {
                if letter.isLetter { isStart = false }
                if ".!?".contains(letter) { isStart = true }
            }
            return isStart ? letter.uppercased() : String(letter)
        }
        return sentence.joined().replacingOccurrences(of: #"\bi\b"#, with: "I", options: .regularExpression)
    }
}

/// Finds the text on a page and writes other text in its place. Everything happens on the phone.
enum PageText {
    private static let mostPixels = 40_000_000

    static func find(in image: CGImage, language: String) throws -> [TextRegion] {
        let size = CGSize(width: image.width, height: image.height)
        guard image.width >= 32, image.height >= 32, image.width * image.height <= mostPixels else { return [] }
        // Long strips are read in overlapping parts, because small letters get lost when they are read at once
        let step = min(max(size.width * 2, 1200), 2400)
        var lines: [TextRegion] = []
        for top in stride(from: 0, to: size.height, by: step) {
            let part = CGRect(x: 0, y: top - step / 4, width: size.width, height: step * 1.5)
                .intersection(CGRect(origin: .zero, size: size)).integral
            guard part.height >= 32, let picture = image.cropping(to: part) else { continue }
            lines += try read(picture, language: language)
                .map { line in
                    var line = line
                    line.frame.origin.y += part.minY
                    return line
                }
                .filter { $0.frame.midY >= top && $0.frame.midY < top + step }
        }
        let isDense = ["ja", "zh"].contains(language)
        return TextRegion.merge(lines, isRightToLeft: language == "ja")
            .map { region in
                var region = region
                region.text = TextRegion.clean(region.text, hasSpaces: !isDense)
                return region
            }
            .filter { $0.text.filter(\.isLetter).count > 1 }
    }

    private static func read(_ image: CGImage, language: String) throws -> [TextRegion] {
        let request = VNRecognizeTextRequest()
        request.recognitionLevel = .accurate
        let known = try request.supportedRecognitionLanguages().filter { $0.hasPrefix(language) }
        if language.isEmpty || known.isEmpty {
            request.automaticallyDetectsLanguage = true
        } else {
            request.recognitionLanguages = known
        }
        try VNImageRequestHandler(cgImage: image).perform([request])
        let width = CGFloat(image.width)
        let height = CGFloat(image.height)
        return (request.results ?? []).compactMap { line in
            guard let best = line.topCandidates(1).first, best.confidence >= 0.3 else { return nil }
            // Vision counts from the bottom
            let box = line.boundingBox
            let frame = CGRect(
                x: box.minX * width, y: (1 - box.maxY) * height, width: box.width * width, height: box.height * height
            )
            return TextRegion(frame: frame, text: best.string, lineHeight: min(frame.width, frame.height))
        }
    }

    /// Covers every region with the colour around it and fits the new text in the same place.
    static func write(_ texts: [(TextRegion, String)], on image: CGImage) -> CGImage? {
        let width = image.width
        let height = image.height
        guard let context = CGContext(
            data: nil, width: width, height: height, bitsPerComponent: 8, bytesPerRow: 0,
            space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ) else { return nil }
        let page = CGRect(x: 0, y: 0, width: width, height: height)
        context.draw(image, in: page)
        context.translateBy(x: 0, y: CGFloat(height))
        context.scaleBy(x: 1, y: -1)
        UIGraphicsPushContext(context)
        defer { UIGraphicsPopContext() }
        for (region, text) in texts {
            let margin = region.margin(among: texts.map { $0.0 })
            let box = region.frame.insetBy(dx: -margin, dy: -margin).intersection(page)
            guard !box.isEmpty else { continue }
            let background = colour(around: box, in: context)
            background.colour.setFill()
            UIBezierPath(roundedRect: box, cornerRadius: margin * 2).fill()
            let room = CGSize(width: max(box.width - margin, 1), height: box.height)
            let fitted = fit(text, in: room, largest: region.lineHeight * 1.1, colour: background.isLight ? .black : .white)
            let place = CGRect(
                x: box.minX + margin / 2, y: box.midY - fitted.height / 2, width: room.width, height: fitted.height + 2
            )
            fitted.text.draw(with: place, options: .usesLineFragmentOrigin, context: nil)
        }
        return context.makeImage()
    }

    /// The largest text that fits without a word being cut.
    private static func fit(
        _ text: String, in room: CGSize, largest: CGFloat, colour: UIColor
    ) -> (text: NSAttributedString, height: CGFloat) {
        let style = NSMutableParagraphStyle()
        style.alignment = .center
        let words = text.split(separator: " ")
        var size = min(max(largest, 9), 96)
        while true {
            let attributes: [NSAttributedString.Key: Any] = [
                .font: UIFont.boldSystemFont(ofSize: size), .foregroundColor: colour, .paragraphStyle: style,
            ]
            let result = NSAttributedString(string: text, attributes: attributes)
            let endless = CGSize(width: room.width, height: .greatestFiniteMagnitude)
            let height = result.boundingRect(with: endless, options: .usesLineFragmentOrigin, context: nil).height
            let fits = height <= room.height
                && words.allSatisfy { (String($0) as NSString).size(withAttributes: attributes).width <= room.width }
            if fits || size <= 9 { return (result, height) }
            size = max(size * 0.92, 9)
        }
    }

    /// The most common colour on the edge of `box`.
    private static func colour(around box: CGRect, in context: CGContext) -> (colour: UIColor, isLight: Bool) {
        guard let data = context.data else { return (.white, true) }
        let pixels = data.assumingMemoryBound(to: UInt8.self)
        let left = max(Int(box.minX), 0)
        let top = max(Int(box.minY), 0)
        let right = min(max(Int(box.maxX) - 1, left), context.width - 1)
        let bottom = min(max(Int(box.maxY) - 1, top), context.height - 1)
        var groups: [Int: [(Int, Int, Int)]] = [:]
        func add(_ x: Int, _ y: Int) {
            let start = y * context.bytesPerRow + x * 4
            let (red, green, blue) = (Int(pixels[start]), Int(pixels[start + 1]), Int(pixels[start + 2]))
            groups[red / 32 * 64 + green / 32 * 8 + blue / 32, default: []].append((red, green, blue))
        }
        for x in stride(from: left, through: right, by: max((right - left) / 24, 1)) {
            add(x, top)
            add(x, bottom)
        }
        for y in stride(from: top, through: bottom, by: max((bottom - top) / 24, 1)) {
            add(left, y)
            add(right, y)
        }
        let common = groups.values.max { $0.count < $1.count } ?? [(255, 255, 255)]
        let (red, green, blue) = common[common.count / 2]
        let light = (0.299 * Double(red) + 0.587 * Double(green) + 0.114 * Double(blue)) / 255
        let colour = UIColor(red: CGFloat(red) / 255, green: CGFloat(green) / 255, blue: CGFloat(blue) / 255, alpha: 1)
        return (colour, light > 0.6)
    }
}
