import XCTest
@testable import Yoruna

/// The same cases as in the Android app, so that both read a page alike.
final class TranslationTests: XCTestCase {
    private static let white: UInt32 = 0xFFFFFF

    private func region(_ left: Int, _ top: Int, _ right: Int, _ bottom: Int, _ text: String, _ size: CGFloat = 20) -> TextRegion {
        TextRegion(frame: Box(left, top, right, bottom).rect, text: text, lineHeight: size)
    }

    private func finder(_ width: Int, _ height: Int, isWhite: @escaping (Int, Int) -> Bool) -> BubbleFinder {
        BubbleFinder(width: width, height: height) { box in
            var colours: [UInt32] = []
            colours.reserveCapacity(box.width * box.height)
            for y in box.top..<box.bottom {
                for x in box.left..<box.right { colours.append(isWhite(x, y) ? Self.white : 0) }
            }
            return colours
        }
    }

    private func sentences(_ regions: [TextRegion]) -> [String] {
        regions.map { TextRegion.clean($0.text, hasSpaces: true) }
    }

    func testWideLinesAreOneSentence() {
        let lines = [
            region(321, 890, 377, 930, "ARE", 40),
            region(279, 952, 422, 986, "YOU EVEN", 34),
            region(276, 1011, 424, 1045, "LISTENING", 34),
            region(293, 1068, 408, 1103, "TO ME?", 35),
        ]
        XCTAssertEqual(sentences(TextRegion.merge(lines, isRightToLeft: false)), ["ARE YOU EVEN LISTENING TO ME?"])
        let two = [region(669, 917, 823, 1054, "ALL YOU DO", 22), region(850, 917, 979, 1009, "AND YET YOU", 22)]
        XCTAssertEqual(TextRegion.merge(two, isRightToLeft: false).count, 2)
    }

    func testLinesOfOverlappingBubblesAreNotMixedUp() {
        let lines = [
            region(0, 0, 180, 20, "ONE"),
            region(0, 35, 100, 55, "TWO"),
            region(0, 70, 100, 90, "THREE"),
            region(120, 45, 220, 65, "FOUR"),
            region(120, 80, 220, 100, "FIVE"),
        ]
        XCTAssertEqual(sentences(TextRegion.merge(lines, isRightToLeft: false)), ["ONE TWO THREE FOUR FIVE"])
    }

    func testPiecesAtTheSameHeightAreReadFromTheLeft() {
        let pieces = [region(110, 0, 200, 20, "THERE"), region(0, 4, 100, 24, "HELLO")]
        XCTAssertEqual(sentences(TextRegion.merge(pieces, isRightToLeft: false)), ["HELLO THERE"])
    }

    func testSmallKanaAreNotReadAsWords() {
        let lines = [
            region(100, 0, 140, 200, "漢字", 40), region(142, 0, 158, 200, "かんじ", 16), region(300, 0, 340, 200, "です", 40),
        ]
        XCTAssertEqual(TextRegion.withoutReadings(lines).map(\.text), ["漢字", "", "です"])
    }

    func testTheOutlineOfABubbleCountsMoreThanTheDistance() throws {
        let finder = finder(400, 200) { x, y in
            (20...380).contains(x) && (20...180).contains(y) && ![20, 200, 380].contains(x) && ![20, 180].contains(y)
        }
        let lines = [
            region(110, 60, 196, 80, "ONE"), region(110, 105, 196, 125, "TWO"),
            region(204, 60, 290, 80, "THREE"), region(204, 105, 290, 125, "FOUR"),
        ].map { line in
            var line = line
            line.bubble = finder.find(line)
            return line
        }
        let merged = TextRegion.merge(lines, isRightToLeft: false)
        XCTAssertEqual(Set(sentences(merged)), ["ONE TWO", "THREE FOUR"])
        let first = try XCTUnwrap(merged.first { $0.text.hasPrefix("ONE") })
        let room = try XCTUnwrap(first.bubble).room(for: first.box, part: 1)
        XCTAssertTrue((21...26).contains(room.left), "\(room)")
        XCTAssertTrue((194...200).contains(room.right), "\(room)")
        XCTAssertTrue((21...26).contains(room.top), "\(room)")
        XCTAssertTrue((174...180).contains(room.bottom), "\(room)")
    }

    func testTwoTextsInOneBubbleDoNotShareRoom() throws {
        let finder = finder(400, 800) { x, y in (21..<380).contains(x) && (21..<280).contains(y) }
        let one = region(200, 80, 340, 100, "ONE")
        let two = region(60, 130, 180, 150, "TWO")
        let bubble = try XCTUnwrap(finder.find(one))
        let upper = bubble.room(for: one.box, part: 1, others: [two.box])
        let lower = bubble.room(for: two.box, part: 1, others: [one.box])
        XCTAssertFalse(upper.touches(lower))
        XCTAssertTrue(upper.touches(one.box))
        XCTAssertTrue(lower.touches(two.box))
        XCTAssertTrue(bubble.room(for: one.box, part: 1).touches(bubble.room(for: two.box, part: 1)))
    }

    func testTextOnThePageItselfHasNoBubble() {
        XCTAssertNil(finder(1000, 1000) { _, _ in true }.find(region(450, 490, 550, 510, "HELLO")))
    }

    func testBubblesThatRunIntoEachOtherKeepTheirOwnText() {
        let finder = finder(1000, 500) { x, y in
            let first = (x - 520) * (x - 520) + (y - 150) * (y - 150)
            let second = (x - 400) * (x - 400) + (y - 290) * (y - 290)
            return first < 120 * 120 || second < 90 * 90
        }
        let lines = [
            region(460, 110, 580, 134, "WHEN YOU", 24), region(460, 142, 580, 166, "DO THAT", 24),
            region(340, 270, 440, 294, "I CANNOT", 24), region(340, 302, 440, 326, "WORK", 24),
        ].map { line in
            var line = line
            line.bubble = finder.find(line)
            return line
        }
        let pieces = TextRegion.merge(lines, isRightToLeft: false).flatMap { TextRegion.split($0, isRightToLeft: false) }
        XCTAssertEqual(sentences(pieces), ["WHEN YOU DO THAT", "I CANNOT WORK"])
    }

    func testOverlookedWordsAreNoticed() throws {
        let word = Box(260, 178, 340, 198)
        let read = Box(200, 150, 400, 170)
        let finder = finder(600, 400) { x, y in
            let pixel = Box(x, y, x + 1, y + 1)
            return (100...500).contains(x) && (80...280).contains(y) && !word.contains(pixel) && !read.contains(pixel)
        }
        let line = region(200, 150, 400, 170, "HELLO")
        let bubble = try XCTUnwrap(finder.find(line))
        let missing = bubble.missing(around: line)
        XCTAssertEqual(missing.count, 1)
        XCTAssertTrue(try XCTUnwrap(missing.first).grown(by: 1).contains(word))
        var both = region(200, 150, 400, 198, "HELLO YOU")
        both.lines = [line, region(260, 178, 340, 198, "YOU")]
        XCTAssertEqual(bubble.missing(around: both), [])
    }

    func testMisreadLettersArePutRight() {
        let cases = [
            "ALREAD4. 4OU G0T IT|": "ALREADY. YOU GOT IT",
            "THE 4TH, 100 AND 40": "THE 4TH, 100 AND 40",
            "MIRAND0, AGENT007": "MIRANDO, AGENT007",
            "없어요:": "없어요...",
            "E-EH.:": "E-EH...",
            "THIS IS THE PLAN:": "THIS IS THE PLAN:",
            "AT 10:30..": "AT 10:30..",
        ]
        for (text, wanted) in cases { XCTAssertEqual(TextRegion.clean(text, hasSpaces: true), wanted) }
        XCTAssertEqual(TextRegion.lowerCapitals("WHERE IS KUROSE-SAN?"), "Where is Kurose-san?")
    }

    func testSpanishSentencesKeepTheirFirstMark() {
        XCTAssertEqual(TextRegion.openMarks("iLO SABÍA! żQUÉ HACES?"), "¡LO SABÍA! ¿QUÉ HACES?")
        XCTAssertEqual(TextRegion.openMarks("ižE-EH?!"), "¡¿E-EH?!")
        XCTAssertEqual(TextRegion.openMarks("éVERDAD? Es él"), "¿VERDAD? Es él")
        XCTAssertEqual(TextRegion.openMarks("Sí, y la isla"), "Sí, y la isla")
    }

    func testLettersThatAreReadTwiceCountOnce() {
        let sentence = region(100, 100, 300, 200, "ASÍ QUE ES EN MI CASA")
        let part = region(110, 90, 180, 125, "ASÍ QUE")
        let again = region(112, 92, 182, 127, "ASI QUE")
        XCTAssertTrue(part.isRepeated(by: sentence))
        XCTAssertFalse(sentence.isRepeated(by: part))
        XCTAssertFalse(region(110, 60, 180, 105, "HOLA").isRepeated(by: sentence))
        XCTAssertTrue(again.isRepeated(by: part))
        XCTAssertFalse(part.isRepeated(by: again))
    }

    func testTheWebsiteOfTheTranslatorsIsLeftAlone() {
        XCTAssertTrue(TextRegion.isAddress("A fb.com/some.page"))
        XCTAssertTrue(TextRegion.isAddress("@some.online"))
        XCTAssertFalse(TextRegion.isAddress("Wait...Come here"))
        XCTAssertFalse(TextRegion.isAddress("LOOK AT SOME.COM, IT IS GREAT"))
    }

    func testAnswersOfTheTranslatorAreRead() throws {
        XCTAssertEqual(
            try OnlineTranslator.parse(Data(#"["Halo \"dunia\"","Apa & siapa?"]"#.utf8)), ["Halo \"dunia\"", "Apa & siapa?"]
        )
        XCTAssertEqual(try OnlineTranslator.parse(Data(#"[["Halo","en"],["Ya","ja"]]"#.utf8)), ["Halo", "Ya"])
        XCTAssertThrowsError(try OnlineTranslator.parse(Data("<html>".utf8)))
        let texts = [String](repeating: String(repeating: "a", count: 1000), count: 10)
        let parts = OnlineTranslator.split(texts)
        XCTAssertEqual(parts.flatMap { $0 }, texts)
        XCTAssertTrue(parts.allSatisfy { $0.joined().count <= 3000 })
        XCTAssertEqual(OnlineTranslator.code("zh-hk"), "zh-TW")
        XCTAssertEqual(OnlineTranslator.code("es-la"), "es")
        XCTAssertEqual(OnlineTranslator.form(["a & b", "ya"]), "q=a%20%26%20b&q=ya")
    }

    func testTranslationsSoundLikeTalking() {
        func polish(_ text: String, _ source: String = "", to target: String = "id") -> String {
            Wording.polish(source, text, to: target)
        }
        XCTAssertEqual(polish("Mungkin Anda bisa. Saya tidak."), "Mungkin kamu bisa. Aku tidak.")
        XCTAssertEqual(polish("Anda, karena Anda dan ANDA"), "Kamu, karena kamu dan KAMU")
        XCTAssertEqual(polish("Hai? Tunggu", "¿EH? ESPERA"), "Hah? Tunggu")
        XCTAssertEqual(polish("Hai", "HOLA"), "Hai")
        XCTAssertEqual(polish("Apa ?! Tunggu ..."), "Apa?! Tunggu...")
        XCTAssertEqual(polish("Kaki saya, bukan kaki Anda"), "Kakiku, bukan kakimu")
        XCTAssertEqual(polish("Mereka punya", "Han"), "Han")
        XCTAssertEqual(polish("Anda", to: "ms"), "Anda")
        let korean = "모리시타 씨 쉬는 날엔"
        XCTAssertEqual(polish("Tuan Morishita, pada hari libur", korean), "Morishita, pada hari libur")
        XCTAssertEqual(polish("Mr. Morishita, on days off", korean, to: "en"), "Morishita, on days off")
        XCTAssertEqual(polish("Tuan Smith", "MISTER SMITH"), "Tuan Smith")
    }
}

final class EyeComfortTests: XCTestCase {
    private var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(secondsFromGMT: 0)!
        return calendar
    }

    private func at(_ hour: Double) -> Date { Date(timeIntervalSince1970: hour * 3600) }

    func testTheNightFilterFadesInAndOut() {
        let wanted: [(Double, Double)] = [(12, 0), (18.75, 0), (19, 0), (19.5, 0.5), (20, 1), (0, 1), (5, 1), (5.5, 0.5), (6, 0)]
        for (hour, part) in wanted {
            XCTAssertEqual(NightFilter.partOfNight(at(hour), calendar: calendar), part, accuracy: 0.001, "\(hour)")
        }
        XCTAssertNil(NightFilter.strong.color(at: at(12), calendar: calendar))
        XCTAssertNil(NightFilter.off.color(at: at(0), calendar: calendar))
        XCTAssertNotNil(NightFilter.strong.color(at: at(0), calendar: calendar))
    }

    func testABreakComesAfterTheChosenTimeAndCountsAgain() {
        var eyes = EyeBreak()
        var never = EyeBreak()
        var breaks: [Int] = []
        for second in stride(from: 0, through: 61 * 60, by: 30) {
            let now = Date(timeIntervalSince1970: Double(second))
            if eyes.tick(at: now, everyMinutes: 30) { breaks.append(second / 60) }
            XCTAssertFalse(never.tick(at: now, everyMinutes: 0))
        }
        XCTAssertEqual(breaks, [30, 60])
    }

    func testARestStartsTheCountOverAndAShortPauseDoesNot() {
        var eyes = EyeBreak()
        func read(from start: Int, minutes: Int) -> Bool {
            var isBreak = false
            for second in stride(from: start * 60, through: (start + minutes) * 60, by: 30)
            where eyes.tick(at: Date(timeIntervalSince1970: Double(second)), everyMinutes: 20) { isBreak = true }
            return isBreak
        }
        XCTAssertFalse(read(from: 0, minutes: 15))
        XCTAssertFalse(read(from: 17, minutes: 4))
        XCTAssertTrue(read(from: 21, minutes: 1))
        XCTAssertFalse(read(from: 22, minutes: 15))
        XCTAssertFalse(read(from: 47, minutes: 15))
    }

    @MainActor
    func testTheWeekEndsWithToday() {
        let goal = ReadingGoal(store: UserDefaults(suiteName: UUID().uuidString)!)
        let today = Date(timeIntervalSince1970: 1_798_430_000)
        goal.add(seconds: 600, now: today)
        goal.add(seconds: 1200, now: today.addingTimeInterval(-2 * 86400))
        XCTAssertEqual(goal.week(now: today).map(\.minutes), [0, 0, 0, 0, 20, 0, 10])
    }
}
