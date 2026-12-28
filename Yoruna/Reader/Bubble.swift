import CoreGraphics

/// A rectangle on a page, in pixels. The right and bottom edges are outside of it.
struct Box: Hashable {
    var left: Int
    var top: Int
    var right: Int
    var bottom: Int

    init(_ left: Int, _ top: Int, _ right: Int, _ bottom: Int) {
        self.left = left
        self.top = top
        self.right = right
        self.bottom = bottom
    }

    init(_ rect: CGRect) {
        self.init(
            Int(rect.minX.rounded(.down)), Int(rect.minY.rounded(.down)),
            Int(rect.maxX.rounded(.up)), Int(rect.maxY.rounded(.up))
        )
    }

    var width: Int { right - left }
    var height: Int { bottom - top }
    var longSide: Int { max(width, height) }
    var shortSide: Int { min(width, height) }
    var rect: CGRect { CGRect(x: left, y: top, width: width, height: height) }

    func grown(by size: Int) -> Box { Box(left - size, top - size, right + size, bottom + size) }

    func contains(_ other: Box) -> Bool {
        other.left >= left && other.top >= top && other.right <= right && other.bottom <= bottom
    }

    func touches(_ other: Box) -> Bool {
        left < other.right && other.left < right && top < other.bottom && other.top < bottom
    }

    /// The part that both have, or nil.
    func shared(with other: Box) -> Box? {
        guard touches(other) else { return nil }
        return Box(max(left, other.left), max(top, other.top), min(right, other.right), min(bottom, other.bottom))
    }

    func union(_ other: Box) -> Box {
        Box(min(left, other.left), min(top, other.top), max(right, other.right), max(bottom, other.bottom))
    }

    /// Squared, and 0 inside of the box.
    func distance(toX x: Int, y: Int) -> Int {
        let across = max(left - x, x - right, 0)
        let down = max(top - y, y - bottom, 0)
        return across * across + down * down
    }
}

/// The area of one colour around a text: the inside of its speech bubble, unless it `isOpen`. It is kept as a grid of
/// cells that are `cell` pixels wide.
final class Bubble: @unchecked Sendable {
    /// Whether the colour goes on without an end, so that this is not a bubble.
    let isOpen: Bool
    /// Red, green and blue, as in 0xFFFFFF.
    let colour: UInt32

    private let left: Int
    private let top: Int
    private let cell: Int
    private let columns: Int
    private let rows: Int
    private let filled: [Bool]
    /// Everything inside that has another colour: letters and small drawings.
    private lazy var marks: [Box] = findMarks()

    init(left: Int, top: Int, cell: Int, columns: Int, rows: Int, filled: [Bool], isOpen: Bool, colour: UInt32) {
        self.left = left
        self.top = top
        self.cell = cell
        self.columns = columns
        self.rows = rows
        self.filled = filled
        self.isOpen = isOpen
        self.colour = colour
    }

    private func isFilled(_ x: Int, _ y: Int) -> Bool {
        x >= 0 && x < columns && y >= 0 && y < rows && filled[y * columns + x]
    }

    /// Whether `region` stands in this area. Letters of the lines next to it may be in the way.
    func contains(_ region: TextRegion) -> Bool {
        let ring = Self.ring(around: region, left: left, top: top, cell: cell)
        return ring.filter { isFilled($0.x, $0.y) }.count * 10 >= ring.count * 3
    }

    private func findMarks() -> [Box] {
        var seen = filled
        var queue = [Int](repeating: 0, count: filled.count)
        var found: [Box] = []
        for start in 0..<filled.count where !seen[start] {
            var box = Box(start % columns, start / columns, start % columns + 1, start / columns + 1)
            var next = 0
            var end = 1
            queue[0] = start
            seen[start] = true
            while next < end {
                let x = queue[next] % columns
                let y = queue[next] / columns
                next += 1
                box = box.union(Box(x, y, x + 1, y + 1))
                for nextY in max(y - 1, 0)...min(y + 1, rows - 1) {
                    for nextX in max(x - 1, 0)...min(x + 1, columns - 1) {
                        let index = nextY * columns + nextX
                        if seen[index] { continue }
                        seen[index] = true
                        queue[end] = index
                        end += 1
                    }
                }
            }
            // What reaches the edge is around the bubble, not in it
            if box.left > 0, box.top > 0, box.right < columns, box.bottom < rows {
                found.append(Box(
                    left + box.left * cell, top + box.top * cell, left + box.right * cell, top + box.bottom * cell
                ))
            }
        }
        return found
    }

    /// Marks as large as letters next to `region` that are not in its lines, so they were probably overlooked.
    func missing(around region: TextRegion) -> [Box] {
        let size = Int(region.lineHeight)
        let lines = (region.lines.isEmpty ? [region] : region.lines).map { $0.box.grown(by: size / 3) }
        let near = region.box.grown(by: size * 3 / 2)
        return marks.filter { mark in
            mark.longSide >= size / 2 && mark.longSide <= size * 8
                && mark.shortSide >= size / 6 && mark.shortSide <= size * 2
                && near.contains(mark) && !lines.contains { $0.contains(mark) }
        }
    }

    /// Dots, commas and the like right next to `region`, which are left over when only its words are covered.
    func dots(around region: TextRegion) -> [Box] {
        let size = Int(region.lineHeight)
        let near = region.box.grown(by: size)
        return marks.filter { $0.longSide <= size * 3 / 2 && near.contains($0) }
    }

    /// Letters that nobody could read in one of the `places`, which would be hidden only in part.
    func hidden(under places: [Box], lineHeight: Int) -> [Box] {
        marks.filter { mark in mark.longSide <= lineHeight * 2 && places.contains { mark.touches($0) } }
    }

    /// The place for a translation of the text in `box`. It starts from the middle `part` of the height and takes the
    /// free room next to it first. Upright text gets wider that way, which suits languages that are read sideways.
    ///
    /// `others` are places of the other texts in this area, which keep the room that is closer to them.
    func room(for box: Box, part: Double, others: [Box] = []) -> Box {
        // The edges of the letters are a bit outside of the box
        let textLeft = (box.left - left) / cell - 2
        let textRight = (box.right - left) / cell + 2
        let textTop = (box.top - top) / cell - 2
        let textBottom = (box.bottom - top) / cell + 2

        func isFree(_ x: Int, _ y: Int) -> Bool {
            guard x >= 0, x < columns, y >= 0, y < rows else { return false }
            let isText = x >= textLeft && x <= textRight && y >= textTop && y <= textBottom
            guard isText || filled[y * columns + x] else { return false }
            if others.isEmpty { return true }
            let distance = box.distance(toX: left + x * cell, y: top + y * cell)
            return others.allSatisfy { $0.distance(toX: left + x * cell, y: top + y * cell) > distance }
        }

        func clamp(_ value: Int, _ least: Int, _ most: Int) -> Int { min(max(value, least), most) }

        var x1 = clamp((box.left - left) / cell, 0, columns - 1)
        var x2 = clamp((box.right - 1 - left) / cell, x1, columns - 1)
        let middle = ((box.top + box.bottom) / 2 - top) / cell
        let half = Int(Double(box.height) * part / 2 / Double(cell))
        var y1 = clamp(middle - half, 0, rows - 1)
        var y2 = clamp(middle + half, y1, rows - 1)

        var grows = true
        while grows {
            let canLeft = (y1...y2).allSatisfy { isFree(x1 - 1, $0) }
            let canRight = (y1...y2).allSatisfy { isFree(x2 + 1, $0) }
            if canLeft { x1 -= 1 }
            if canRight { x2 += 1 }
            grows = canLeft || canRight
        }
        // No room was found past the letters, so what is there is the outline
        if x1 >= textLeft { x1 = min(max(x1, (box.left - left) / cell), x2) }
        if x2 <= textRight { x2 = max(min(x2, (box.right - 1 - left) / cell), x1) }
        grows = true
        while grows {
            let canUp = (x1...x2).allSatisfy { isFree($0, y1 - 1) }
            let canDown = (x1...x2).allSatisfy { isFree($0, y2 + 1) }
            if canUp { y1 -= 1 }
            if canDown { y2 += 1 }
            grows = canUp || canDown
        }
        if y1 >= textTop { y1 = max(y1, min((box.top - top) / cell, y2)) }
        if y2 <= textBottom { y2 = max(min(y2, (box.bottom - 1 - top) / cell), y1) }
        return Box(left + x1 * cell, top + y1 * cell, left + (x2 + 1) * cell, top + (y2 + 1) * cell)
    }

    /// The cells right around `region`, in a grid that starts at `left` and `top`.
    static func ring(around region: TextRegion, left: Int, top: Int, cell: Int) -> [(x: Int, y: Int)] {
        func cells(_ distance: Int) -> Int { distance >= 0 ? distance / cell : -((cell - 1 - distance) / cell) }
        let box = region.box.grown(by: max(Int(region.lineHeight) / 5, cell))
        let x1 = cells(box.left - left)
        let x2 = max(cells(box.right - left), x1)
        let y1 = cells(box.top - top)
        let y2 = max(cells(box.bottom - top), y1)
        var ring: [(x: Int, y: Int)] = []
        for x in x1...x2 {
            ring.append((x, y1))
            ring.append((x, y2))
        }
        for y in y1...y2 where y != y1 && y != y2 {
            ring.append((x1, y))
            ring.append((x2, y))
        }
        return ring
    }
}

/// Finds the speech bubbles of a page by filling the colour around a text until the outline stops it.
final class BubbleFinder {
    private let width: Int
    private let height: Int
    /// Gives the colours in a box, row by row.
    private let pixels: (Box) -> [UInt32]
    private var areas: [Bubble] = []

    init(width: Int, height: Int, pixels: @escaping (Box) -> [UInt32]) {
        self.width = width
        self.height = height
        self.pixels = pixels
    }

    /// The bubble around `region`, or nil when it stands on the page itself or on a drawing.
    func find(_ region: TextRegion) -> Bubble? {
        if let known = areas.first(where: { $0.contains(region) }) { return known.isOpen ? nil : known }
        guard let area = fill(around: region) else { return nil }
        areas.append(area)
        return area.isOpen ? nil : area
    }

    private func fill(around region: TextRegion) -> Bubble? {
        let size = Int(region.lineHeight)
        let reach = min(max(size * 16, 160), 640)
        let box = region.box
        let window = Box(
            max(box.left - reach, 0), max(box.top - reach, 0), min(box.right + reach, width), min(box.bottom + reach, height)
        )
        let cell = min(max(size / 10, 1), 4)
        let columns = window.width / cell
        let rows = window.height / cell
        guard columns >= 3, rows >= 3 else { return nil }
        let colours = pixels(window)
        guard colours.count == window.width * window.height else { return nil }
        let ring = Bubble.ring(around: region, left: window.left, top: window.top, cell: cell)
            .filter { $0.x >= 0 && $0.x < columns && $0.y >= 0 && $0.y < rows }
        guard !ring.isEmpty else { return nil }
        let colour = Self.mostCommon(ring.map { colours[$0.y * cell * window.width + $0.x * cell] })

        // 0 is not looked at yet, 1 is another colour, 2 and up are the areas
        var marks = [Int32](repeating: 0, count: columns * rows)
        var queue = [Int](repeating: 0, count: columns * rows)
        var name: Int32 = 2
        var end = 0
        var isOpen = false

        func isColour(_ x: Int, _ y: Int) -> Bool {
            for pixelY in (y * cell)..<((y + 1) * cell) {
                for pixelX in (x * cell)..<((x + 1) * cell)
                where !Self.isSame(colours[pixelY * window.width + pixelX], colour) {
                    return false
                }
            }
            return true
        }

        func visit(_ x: Int, _ y: Int) {
            guard x >= 0, x < columns, y >= 0, y < rows else {
                // The edge of the page ends a bubble, the edge of the window does not
                let isPageEdge = (x < 0 && window.left == 0) || (y < 0 && window.top == 0)
                    || (x >= columns && window.right == width) || (y >= rows && window.bottom == height)
                if !isPageEdge { isOpen = true }
                return
            }
            let index = y * columns + x
            guard marks[index] == 0 else { return }
            if isColour(x, y) {
                marks[index] = name
                queue[end] = index
                end += 1
            } else {
                marks[index] = 1
            }
        }

        var best: Int32 = 0
        var bestCount = 0
        var isBestOpen = false
        // The colour of a whole page is not a bubble either. Strips can be cut into low pictures.
        let mostPixels = width * min(max(height, width), width * 2) * 3 / 10
        for seed in ring where marks[seed.y * columns + seed.x] == 0 {
            var next = 0
            end = 0
            isOpen = false
            visit(seed.x, seed.y)
            while next < end {
                let x = queue[next] % columns
                let y = queue[next] / columns
                next += 1
                visit(x - 1, y)
                visit(x + 1, y)
                visit(x, y - 1)
                visit(x, y + 1)
            }
            if end == 0 { continue }
            let count = ring.filter { marks[$0.y * columns + $0.x] == name }.count
            if count > bestCount {
                best = name
                bestCount = count
                isBestOpen = isOpen || end * cell * cell > mostPixels
            }
            name += 1
        }
        guard best != 0 else { return nil }
        return Bubble(
            left: window.left, top: window.top, cell: cell, columns: columns, rows: rows,
            filled: marks.map { $0 == best }, isOpen: isBestOpen, colour: colour
        )
    }

    private static func parts(_ colour: UInt32) -> (red: Int, green: Int, blue: Int) {
        (Int(colour >> 16 & 0xFF), Int(colour >> 8 & 0xFF), Int(colour & 0xFF))
    }

    /// The compression of pictures changes colours a bit.
    private static func isSame(_ one: UInt32, _ other: UInt32) -> Bool {
        let first = parts(one)
        let second = parts(other)
        return abs(first.red - second.red) <= 40 && abs(first.green - second.green) <= 40
            && abs(first.blue - second.blue) <= 40
    }

    static func mostCommon(_ colours: [UInt32]) -> UInt32 {
        var groups: [Int: [UInt32]] = [:]
        for colour in colours {
            let part = parts(colour)
            groups[part.red / 32 * 64 + part.green / 32 * 8 + part.blue / 32, default: []].append(colour)
        }
        guard let common = groups.values.max(by: { $0.count < $1.count }) else { return 0xFFFFFF }
        return common[common.count / 2]
    }
}
