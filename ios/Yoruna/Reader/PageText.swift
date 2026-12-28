import UIKit
import Vision

/// The pixels of a page, to look at and to draw on.
final class PageCanvas {
    let context: CGContext

    init?(_ image: CGImage) {
        guard let context = CGContext(
            data: nil, width: image.width, height: image.height, bitsPerComponent: 8, bytesPerRow: 0,
            space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ) else { return nil }
        context.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
        self.context = context
    }

    private var page: Box { Box(0, 0, context.width, context.height) }

    /// The colours in `box`, row by row, as in 0xFFFFFF.
    func colours(in box: Box) -> [UInt32] {
        guard let data = context.data, page.contains(box), box.width > 0, box.height > 0 else { return [] }
        let bytes = data.assumingMemoryBound(to: UInt8.self)
        var colours: [UInt32] = []
        colours.reserveCapacity(box.width * box.height)
        for y in box.top..<box.bottom {
            var start = y * context.bytesPerRow + box.left * 4
            for _ in 0..<box.width {
                colours.append(UInt32(bytes[start]) << 16 | UInt32(bytes[start + 1]) << 8 | UInt32(bytes[start + 2]))
                start += 4
            }
        }
        return colours
    }

    /// The most common colour on the edge of `rect`.
    func colour(around rect: CGRect) -> UInt32 {
        guard let box = Box(rect).shared(with: page) else { return 0xFFFFFF }
        var edge: [UInt32] = []
        for x in stride(from: box.left, to: box.right, by: max(box.width / 24, 1)) {
            edge += colours(in: Box(x, box.top, x + 1, box.top + 1))
            edge += colours(in: Box(x, box.bottom - 1, x + 1, box.bottom))
        }
        for y in stride(from: box.top, to: box.bottom, by: max(box.height / 24, 1)) {
            edge += colours(in: Box(box.left, y, box.left + 1, y + 1))
            edge += colours(in: Box(box.right - 1, y, box.right, y + 1))
        }
        return BubbleFinder.mostCommon(edge)
    }
}

/// Finds the text on a page and writes other text in its place. Everything here happens on the phone.
enum PageText {
    private static let mostPixels = 40_000_000
    /// So many bubbles of a page are read twice at most.
    private static let mostLooks = 8

    static func find(in image: CGImage, language: String) throws -> [TextRegion] {
        try sentences(in: image, language: language).flatMap { $0 }
    }

    /// The texts of the speech bubbles. Texts of bubbles that run into each other are together in a list.
    static func sentences(in image: CGImage, language: String) throws -> [[TextRegion]] {
        guard image.width >= 32, image.height >= 32, image.width * image.height <= mostPixels else { return [] }
        let size = CGSize(width: image.width, height: image.height)
        // Long strips are read in overlapping parts, because small letters get lost when they are read at once
        let step = min(max(size.width * 2, 1200), 2400)
        var lines: [TextRegion] = []
        for top in stride(from: 0, to: size.height, by: step) {
            let part = CGRect(x: 0, y: top - step / 4, width: size.width, height: step * 1.5)
            lines += try read(image, in: part, language: language)
                .filter { $0.frame.midY >= top && $0.frame.midY < top + step }
        }
        guard !lines.isEmpty, let canvas = PageCanvas(image) else { return [] }

        let hasColumns = ["ja", "zh"].contains(language)
        let finder = BubbleFinder(width: image.width, height: image.height) { canvas.colours(in: $0) }

        func merge(_ lines: [TextRegion]) -> [TextRegion] {
            let inBubbles = lines
                .map { line -> TextRegion in
                    var line = line
                    line.bubble = finder.find(line)
                    return line
                }
                // Drawn sounds and scribbles are read as nonsense. Inside of a bubble there is hardly any of that.
                .filter { $0.bubble != nil || $0.confidence >= 0.4 }
            let words = language == "ja" ? TextRegion.withoutReadings(inBubbles) : inBubbles
            return TextRegion.merge(words, isRightToLeft: hasColumns)
        }

        func letters(_ regions: [TextRegion]) -> Int { regions.reduce(0) { $0 + $1.text.filter(\.isLetter).count } }

        /// Reads a bubble by itself and larger when some of its words were overlooked.
        var looks = mostLooks
        func complete(_ region: TextRegion) throws -> [TextRegion] {
            guard looks > 0, let bubble = region.bubble else { return [region] }
            let missing = bubble.missing(around: region)
            guard !missing.isEmpty else { return [region] }
            looks -= 1
            let area = missing.reduce(region.box) { $0.union($1) }.grown(by: Int(region.lineHeight))
            let scale = min(max(40 / max(region.lineHeight, 1), 1), 4)
            let again = merge(try read(image, in: area.rect, scale: scale, language: language)).filter { $0.bubble === bubble }
            return letters(again) > letters([region]) ? again : [region]
        }

        let sentences = try merge(lines).flatMap { try complete($0) }.map { region -> [TextRegion] in
            TextRegion.split(region, isRightToLeft: hasColumns)
                .map { piece -> TextRegion in
                    var piece = piece
                    piece.text = TextRegion.clean(piece.text, hasSpaces: !hasColumns)
                    return piece
                }
                .filter { piece in
                    // One character can be a word, but not one letter
                    let isCharacter = piece.bubble != nil && ["ja", "zh", "ko"].contains(language)
                    return piece.text.filter(\.isLetter).count >= (isCharacter ? 1 : 2) && !TextRegion.isAddress(piece.text)
                }
        }
        // A few letters can be read twice, once in the bubble and once as a text by itself
        let all = sentences.flatMap { $0 }
        return sentences
            .map { pieces in pieces.filter { piece in !all.contains { piece.isRepeated(by: $0) } } }
            .filter { !$0.isEmpty }
    }

    /// Reads the part of the page in `area`, `scale` times larger.
    private static func read(
        _ image: CGImage, in area: CGRect, scale: CGFloat = 1, language: String
    ) throws -> [TextRegion] {
        let part = area.intersection(CGRect(x: 0, y: 0, width: image.width, height: image.height)).integral
        guard part.width >= 32, part.height >= 32, let picture = image.cropping(to: part) else { return [] }
        let request = VNRecognizeTextRequest()
        request.recognitionLevel = .accurate
        let known = try request.supportedRecognitionLanguages().filter { $0.hasPrefix(language) }
        if language.isEmpty || known.isEmpty {
            request.automaticallyDetectsLanguage = true
        } else {
            request.recognitionLanguages = known
        }
        try VNImageRequestHandler(cgImage: enlarged(picture, by: scale)).perform([request])
        let isUpright = ["ja", "zh"].contains(language)
        return (request.results ?? []).compactMap { line -> TextRegion? in
            guard let best = line.topCandidates(1).first, best.confidence >= 0.3 else { return nil }
            // Slanted titles and sounds are part of the drawing. Straight text over them would only hide it.
            let across = (line.topRight.x - line.topLeft.x) * part.width
            let up = (line.topRight.y - line.topLeft.y) * part.height
            guard isUpright || abs(atan2(up, across)) < .pi / 6 else { return nil }
            // Vision counts from the bottom
            let box = line.boundingBox
            let frame = CGRect(
                x: part.minX + box.minX * part.width, y: part.minY + (1 - box.maxY) * part.height,
                width: box.width * part.width, height: box.height * part.height
            )
            return TextRegion(
                frame: frame, text: best.string, lineHeight: min(frame.width, frame.height), confidence: best.confidence
            )
        }
    }

    private static func enlarged(_ image: CGImage, by scale: CGFloat) -> CGImage {
        let width = Int(CGFloat(image.width) * scale)
        let height = Int(CGFloat(image.height) * scale)
        guard scale > 1.05, max(width, height) <= 4000, let context = CGContext(
            data: nil, width: width, height: height, bitsPerComponent: 8, bytesPerRow: 0,
            space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ) else { return image }
        context.interpolationQuality = .high
        context.draw(image, in: CGRect(x: 0, y: 0, width: width, height: height))
        return context.makeImage() ?? image
    }

    // MARK: Writing

    /// A translation with its place on the page. The covers hide the old text.
    private struct Note {
        let covers: [CGRect]
        let radius: CGFloat
        let colour: UIColor
        let text: NSAttributedString
        let place: CGRect
    }

    private struct Fitted {
        let text: NSAttributedString
        let size: CGFloat
        let height: CGFloat
    }

    /// Covers the old texts with the colour around them and fits the new ones in the same bubbles.
    ///
    /// `all` are the texts of the whole page, also the ones that stay as they are.
    static func write(
        _ texts: [(TextRegion, String)], among all: [TextRegion]? = nil, scale: CGFloat = 1, on image: CGImage
    ) -> CGImage? {
        guard let canvas = PageCanvas(image) else { return nil }
        let regions = all ?? texts.map { $0.0 }
        let notes = texts.map { region, text in note(for: region, among: regions, text: text, scale: scale, on: canvas) }
        let context = canvas.context
        context.translateBy(x: 0, y: CGFloat(context.height))
        context.scaleBy(x: 1, y: -1)
        UIGraphicsPushContext(context)
        defer { UIGraphicsPopContext() }
        // All old text goes first, so that nothing covers a translation
        for note in notes {
            note.colour.setFill()
            for cover in note.covers { UIBezierPath(roundedRect: cover, cornerRadius: note.radius).fill() }
        }
        for note in notes { note.text.draw(with: note.place, options: .usesLineFragmentOrigin, context: nil) }
        return context.makeImage()
    }

    private static func note(
        for region: TextRegion, among all: [TextRegion], text: String, scale: CGFloat, on canvas: PageCanvas
    ) -> Note {
        let page = CGRect(x: 0, y: 0, width: canvas.context.width, height: canvas.context.height)
        let largest = region.lineHeight * 1.1 * scale
        // Large pages are shown smaller, so their text has to be larger to be read
        let smallest = min(max(page.width / 85, 9), 96)

        guard let bubble = region.bubble else {
            let margin = region.margin(among: all)
            let box = region.frame.insetBy(dx: -margin, dy: -margin).intersection(page)
            let colour = canvas.colour(around: box)
            let width = max(box.width - margin, 1)
            let fitted = fit(text, on: colour, width: width, height: box.height, largest: largest, smallest: smallest)
            let top = box.midY - fitted.height / 2
            // Text that needs more room takes its background along
            let cover = box.union(CGRect(x: box.minX, y: top, width: box.width, height: fitted.height)).intersection(page)
            return Note(
                covers: [cover], radius: margin * 2, colour: uiColour(colour), text: fitted.text,
                place: CGRect(x: box.minX + margin / 2, y: top, width: width, height: fitted.height + 2)
            )
        }

        let padding = region.lineHeight * 0.15
        let others = all.filter { $0 != region && $0.bubble === bubble }.map(\.box)
        var rooms: [Box] = []
        // Round bubbles have more room in the middle, so the search starts from smaller parts of the height too
        for part in [1, 0.85, 0.7, 0.55] {
            let room = bubble.room(for: region.box, part: part, others: others)
            if !rooms.contains(room) { rooms.append(room) }
        }
        var room = rooms[0].rect
        var best: Fitted?
        for candidate in rooms.map(\.rect) {
            let fitted = fit(
                text, on: bubble.colour, width: max(candidate.width - padding * 2, 1), height: candidate.height - padding * 2,
                largest: largest, smallest: smallest
            )
            if let best, best.size >= fitted.size { continue }
            best = fitted
            room = candidate
        }
        let fitted = best ?? Fitted(text: NSAttributedString(string: text), size: smallest, height: room.height)
        let place = CGRect(
            x: room.minX + padding, y: room.midY - fitted.height / 2,
            width: max(room.width - padding * 2, 1), height: fitted.height
        )

        // Words between the lines that nobody could read would only be in the way
        let gap = max(region.lineHeight * 0.15, 2)
        let lines = (region.lines.isEmpty ? [region] : region.lines).map(\.box)
        let around = region.box.grown(by: Int(region.lineHeight / 4))
        var covers = lines + bubble.missing(around: region).filter { around.contains($0) } + bubble.dots(around: region)
        covers += bubble.hidden(under: lines.map { $0.grown(by: Int(gap)) } + [Box(place)], lineHeight: Int(region.lineHeight))
        if let shared = Box(place).shared(with: region.box) { covers.append(shared) }
        return Note(
            covers: covers.map { $0.rect.insetBy(dx: -gap, dy: -gap).intersection(page) }.filter { !$0.isEmpty },
            radius: padding, colour: uiColour(bubble.colour), text: fitted.text,
            place: CGRect(origin: place.origin, size: CGSize(width: place.width, height: place.height + 2))
        )
    }

    /// The largest text that fits without a word being cut.
    private static func fit(
        _ text: String, on background: UInt32, width: CGFloat, height: CGFloat, largest: CGFloat, smallest: CGFloat
    ) -> Fitted {
        let style = NSMutableParagraphStyle()
        style.alignment = .center
        let words = text.split(separator: " ").map { String($0) as NSString }
        var size = min(max(largest, smallest), 96)
        while true {
            let attributes: [NSAttributedString.Key: Any] = [
                .font: UIFont.boldSystemFont(ofSize: size),
                .foregroundColor: isLight(background) ? UIColor.black : UIColor.white,
                .paragraphStyle: style,
            ]
            let result = NSAttributedString(string: text, attributes: attributes)
            let endless = CGSize(width: width, height: .greatestFiniteMagnitude)
            let taken = result.boundingRect(with: endless, options: .usesLineFragmentOrigin, context: nil).height
            let isWhole = words.allSatisfy { $0.size(withAttributes: attributes).width <= width }
            // A word that is cut is harder to read than a small one
            let isSmallest = size <= smallest && (isWhole || size <= smallest * 0.7)
            if isSmallest || (isWhole && taken <= height) { return Fitted(text: result, size: size, height: taken) }
            size = size > smallest ? max(size * 0.92, smallest) : size * 0.92
        }
    }

    private static func isLight(_ colour: UInt32) -> Bool {
        let red = Double(colour >> 16 & 0xFF)
        let green = Double(colour >> 8 & 0xFF)
        let blue = Double(colour & 0xFF)
        return (0.299 * red + 0.587 * green + 0.114 * blue) / 255 > 0.6
    }

    private static func uiColour(_ colour: UInt32) -> UIColor {
        UIColor(
            red: CGFloat(colour >> 16 & 0xFF) / 255, green: CGFloat(colour >> 8 & 0xFF) / 255,
            blue: CGFloat(colour & 0xFF) / 255, alpha: 1
        )
    }
}
