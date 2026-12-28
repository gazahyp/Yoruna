import UIKit
import XCTest
@testable import Yoruna

final class LyricsTests: XCTestCase {
    func testLinesWithTimesAreReadInOrder() throws {
        let lyrics = try XCTUnwrap(Lyrics.synced("[ar:A]\n[00:12.50]Satu\n[00:20.00][01:05.25]Ulang\n[00:30.10]\nTanpa waktu"))
        XCTAssertEqual(lyrics.lines, [
            LyricLine(text: "Satu", time: 12.5),
            LyricLine(text: "Ulang", time: 20),
            LyricLine(text: "♪", time: 30.1),
            LyricLine(text: "Ulang", time: 65.25),
        ])
        XCTAssertNil(lyrics.line(at: 3))
        XCTAssertEqual(lyrics.line(at: 12.5), 0)
        XCTAssertEqual(lyrics.line(at: 25), 1)
        XCTAssertEqual(lyrics.line(at: 500), 3)
    }

    func testAnOffsetMovesEveryLine() {
        XCTAssertEqual(Lyrics.synced("[offset:+500]\n[00:01.00]A")?.lines.first?.time, 0.5)
    }

    func testTextWithoutTimesHasNoCurrentLine() throws {
        let lyrics = try XCTUnwrap(Lyrics.plain("Satu\n\n Dua "))
        XCTAssertEqual(lyrics.lines.map(\.text), ["Satu", "Dua"])
        XCTAssertFalse(lyrics.isSynced)
        XCTAssertNil(lyrics.line(at: 10))
        XCTAssertNil(Lyrics.plain(" \n"))
        XCTAssertNil(Lyrics.synced("Satu"))
    }

    func testTheSearchLeavesOutWhatIsNotPartOfTheName() {
        XCTAssertEqual(LyricsSource.cleanTitle("Yellow (Official Video)"), "Yellow")
        XCTAssertEqual(LyricsSource.cleanTitle("Hati-Hati di Jalan [Official Lyric Video]"), "Hati-Hati di Jalan")
        XCTAssertEqual(LyricsSource.cleanTitle("Clocks (Deliverance)"), "Clocks (Deliverance)")
        XCTAssertEqual(LyricsSource.mainArtist("Coldplay & BTS"), "Coldplay")
        XCTAssertEqual(LyricsSource.mainArtist("Tulus, Raisa"), "Tulus")
        XCTAssertEqual(LyricsSource.mainArtist("Sheila On 7"), "Sheila On 7")
    }

    func testTimesOnlyCountForTheSameRecording() {
        let live = LyricsSource.Answer(duration: 300, plainLyrics: "Live", syncedLyrics: "[00:01.00]Live")
        let studio = LyricsSource.Answer(duration: 267, plainLyrics: "Studio", syncedLyrics: "[00:01.00]Studio")
        XCTAssertEqual(LyricsSource.best([live, studio], duration: 268)?.lines, [LyricLine(text: "Studio", time: 1)])
        XCTAssertEqual(LyricsSource.best([live], duration: 268)?.lines, [LyricLine(text: "Live")])
        XCTAssertNil(LyricsSource.best([], duration: 268))
    }

    func testTheSleepTimerStopsTheMusic() {
        let now = Date(timeIntervalSince1970: 1_000_000)
        let after = SleepTimer.after(minutes: 15, end: now.addingTimeInterval(900))
        XCTAssertNil(after.stopsIn(nil, now: now.addingTimeInterval(899)))
        XCTAssertEqual(after.stopsIn(nil, now: now.addingTimeInterval(900)), 0)
        XCTAssertEqual(SleepTimer.minutesLeft(until: now.addingTimeInterval(900), now: now), 15)
        XCTAssertEqual(SleepTimer.minutesLeft(until: now.addingTimeInterval(59), now: now), 1)

        let song = SleepTimer.endOfSong(title: "A")
        var track = MusicTrack(title: "A", artist: "", artwork: "", isPlaying: true, position: 10, duration: 100)
        XCTAssertNil(song.stopsIn(track))
        track.position = 98
        XCTAssertEqual(try XCTUnwrap(song.stopsIn(track)), 1.7, accuracy: 0.01)
        track.position = 99.9
        XCTAssertEqual(song.stopsIn(track), 0)
        track.title = "B"
        XCTAssertEqual(song.stopsIn(track), 0)
    }
}

@MainActor
final class ReadingGoalTests: XCTestCase {
    private let today = Date(timeIntervalSince1970: 1_798_430_000)
    private func day(_ offset: Int) -> Date { Calendar.current.date(byAdding: .day, value: offset, to: today)! }

    private func makeGoal(minutes: Int) -> ReadingGoal {
        let goal = ReadingGoal(store: UserDefaults(suiteName: UUID().uuidString)!)
        goal.minutes = minutes
        return goal
    }

    func testTheGoalIsReachedOnceADay() {
        let goal = makeGoal(minutes: 10)
        XCTAssertFalse(goal.add(seconds: 360, now: today))
        XCTAssertTrue(goal.add(seconds: 300, now: today))
        XCTAssertFalse(goal.add(seconds: 300, now: today))
        XCTAssertTrue(goal.add(seconds: 600, now: day(1)))
        XCTAssertEqual(goal.minutesRead(now: today), 16)
    }

    func testAStreakEndsWithTheFirstDayThatMissedTheGoal() {
        let goal = makeGoal(minutes: 15)
        for (offset, minutes) in [(-4, 60), (-3, 14), (-2, 15), (-1, 20)] { goal.add(seconds: minutes * 60, now: day(offset)) }
        XCTAssertEqual(goal.streak(now: today), 2)
        goal.add(seconds: 900, now: today)
        XCTAssertEqual(goal.streak(now: today), 3)
        goal.minutes = 0
        XCTAssertEqual(goal.streak(now: today), 0)
    }
}

final class TextRegionTests: XCTestCase {
    private func region(_ left: CGFloat, _ top: CGFloat, _ right: CGFloat, _ bottom: CGFloat, _ text: String, _ size: CGFloat = 20) -> TextRegion {
        TextRegion(frame: CGRect(x: left, y: top, width: right - left, height: bottom - top), text: text, lineHeight: size)
    }

    func testBlocksInOneBubbleAreOneSentence() throws {
        let merged = TextRegion.merge([
            region(100, 130, 200, 150, "YOU GO?"),
            region(100, 100, 200, 120, "WHERE DID"),
            region(500, 100, 600, 120, "HOME"),
        ], isRightToLeft: false)
        XCTAssertEqual(merged.count, 2)
        let bubble = try XCTUnwrap(merged.first { $0.frame.minX == 100 })
        XCTAssertEqual(TextRegion.clean(bubble.text, hasSpaces: true), "WHERE DID YOU GO?")
        XCTAssertEqual(bubble.frame, CGRect(x: 100, y: 100, width: 100, height: 50))
    }

    func testABlockThatTouchesTwoGroupsJoinsThem() {
        let merged = TextRegion.merge(
            [region(0, 0, 100, 20, "a"), region(0, 60, 100, 80, "c"), region(0, 30, 100, 50, "b")], isRightToLeft: false
        )
        XCTAssertEqual(merged.map(\.text), ["a\nb\nc"])
    }

    func testALargeSoundEffectStaysApart() {
        let regions = [region(0, 0, 100, 20, "small"), region(0, 25, 300, 105, "BOOM", 80)]
        XCTAssertEqual(TextRegion.merge(regions, isRightToLeft: false).count, 2)
    }

    func testBlocksThatWouldHideEachOtherBecomeOne() {
        let regions = [region(0, 0, 300, 80, "THE HERO", 40), region(100, 70, 200, 90, "DID IT AGAIN")]
        XCTAssertEqual(TextRegion.merge(regions, isRightToLeft: false).map(\.text), ["THE HERO\nDID IT AGAIN"])
    }

    func testTheCoveredPlacesOfTwoTextsDoNotTouch() {
        let first = region(0, 0, 100, 40, "a", 40)
        let second = region(0, 50, 100, 90, "b", 40)
        XCTAssertEqual(first.margin(among: [first, second]), 5)
        XCTAssertEqual(first.margin(among: [first]), 12)
    }

    func testJapaneseColumnsAreReadFromTheRight() {
        let merged = TextRegion.merge([region(0, 0, 20, 100, "行くの"), region(30, 0, 50, 100, "どこへ")], isRightToLeft: true)
        XCTAssertEqual(merged.map { TextRegion.clean($0.text, hasSpaces: false) }, ["どこへ行くの"])
    }

    func testCapitalsAndCutWordsBecomeANormalSentence() {
        XCTAssertEqual(TextRegion.clean("I UNDER-\nSTAND\nYOU", hasSpaces: true), "I UNDERSTAND YOU")
        XCTAssertEqual(TextRegion.lowerCapitals("WHERE ARE YOU? I AM HERE."), "Where are you? I am here.")
        XCTAssertEqual(TextRegion.lowerCapitals("Where is Tom?"), "Where is Tom?")
        XCTAssertEqual(TextRegion.lowerCapitals("OK"), "OK")
    }

    /// Reads a drawn page and writes other words in the bubble. The pictures are kept to look at.
    func testAPageIsReadAndWritten() throws {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        let page = UIGraphicsImageRenderer(size: CGSize(width: 800, height: 1200), format: format).image { context in
            UIColor.darkGray.setFill()
            context.fill(CGRect(x: 0, y: 0, width: 800, height: 1200))
            UIColor.white.setFill()
            UIBezierPath(ovalIn: CGRect(x: 180, y: 260, width: 440, height: 260)).fill()
            let style = NSMutableParagraphStyle()
            style.alignment = .center
            ("WHERE DID\nYOU GO?" as NSString).draw(
                in: CGRect(x: 200, y: 335, width: 400, height: 140),
                withAttributes: [.font: UIFont.boldSystemFont(ofSize: 44), .paragraphStyle: style]
            )
        }
        let image = try XCTUnwrap(page.cgImage)
        let found: [TextRegion]
        do { found = try PageText.find(in: image, language: "en") } catch {
            throw XCTSkip("This simulator can't read text: \(error)")
        }
        keep(page, "30-halaman-asli")
        XCTAssertEqual(found.map { $0.text.uppercased() }, ["WHERE DID YOU GO?"])
        let result = try XCTUnwrap(PageText.write(found.map { ($0, "Kamu pergi ke mana saja?") }, on: image))
        XCTAssertEqual(result.width, 800)
        XCTAssertEqual(result.height, 1200)
        keep(UIImage(cgImage: result), "31-halaman-terjemahan")
        let again = try PageText.find(in: result, language: "en")
        XCTAssertTrue(again.map(\.text).joined().lowercased().contains("kamu"), "The new text can't be read: \(again)")
    }

    private func keep(_ image: UIImage, _ name: String) {
        let picture = XCTAttachment(image: image)
        picture.name = name
        picture.lifetime = .keepAlways
        add(picture)
    }
}

@MainActor
final class SyncTests: XCTestCase {
    private let old = Date(timeIntervalSince1970: 1000)
    private let new = Date(timeIntervalSince1970: 2000)
    private let manga = Manga(id: "m", origin: .mangaDex, title: "Malam")

    private func library() -> Library {
        Library(file: FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString).json"))
    }

    func testTheLastChangeWins() {
        var one = LibraryEntry(manga: manga, isSaved: true, readChapters: ["1", "2"], pages: ["3": 4])
        one.savedChange = old
        one.readChanges = ["1": old, "2": old]
        one.lastRead = old
        var two = LibraryEntry(manga: manga, isSaved: false, readChapters: ["2", "3"], pages: [:])
        two.savedChange = new
        // Marked as unread later on the other phone
        two.readChanges = ["1": new, "2": old, "3": new]
        two.lastRead = new
        for merged in [one.merged(with: two), two.merged(with: one)] {
            XCTAssertFalse(merged.isSaved)
            XCTAssertEqual(merged.readChapters, ["2", "3"])
            XCTAssertEqual(merged.pages, [:])
            XCTAssertEqual(merged.lastRead, new)
        }
    }

    func testEntriesFromBeforeSyncAreJoined() {
        let one = LibraryEntry(manga: manga, isSaved: true, readChapters: ["1"])
        let two = LibraryEntry(manga: manga, readChapters: ["2"])
        XCTAssertTrue(two.merged(with: one).isSaved)
        XCTAssertEqual(two.merged(with: one).readChapters, ["1", "2"])
    }

    func testTwoPhonesShareAFile() async throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString).json")
        try JSONEncoder().encode(SyncFile(entries: [])).write(to: file)
        let chapter = Chapter(id: "c1", number: "1")
        let first = library()
        let second = library()
        first.toggleSaved(manga)
        first.remember(page: 0, of: 1, chapter: chapter, manga: manga)

        let one = LibrarySync(library: first, store: UserDefaults(suiteName: UUID().uuidString)!)
        await one.use(file)
        XCTAssertFalse(one.hasFailed)
        XCTAssertNotNil(one.lastTime)
        let two = LibrarySync(library: second, store: UserDefaults(suiteName: UUID().uuidString)!)
        await two.use(file)
        XCTAssertTrue(second.isSaved(manga))
        XCTAssertTrue(second.isRead(chapter, of: manga))

        second.setRead(false, chapter, of: manga)
        second.toggleSaved(manga)
        await two.run()
        await one.run()
        XCTAssertFalse(first.isSaved(manga))
        XCTAssertFalse(first.isRead(chapter, of: manga))
    }

    func testAnotherFileIsRefusedAndKept() async throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString).json")
        let other = Data(#"{"nama":"bukan punya Yoruna"}"#.utf8)
        try other.write(to: file)
        let sync = LibrarySync(library: library(), store: UserDefaults(suiteName: UUID().uuidString)!)
        await sync.use(file)
        XCTAssertTrue(sync.hasFailed)
        XCTAssertEqual(try Data(contentsOf: file), other)
    }
}

final class MangaDexTests: XCTestCase {
    func testSmallPicturesAreOnlyUsedWhenAllAreThere() {
        let home = AtHome(baseUrl: "https://a.b", chapter: .init(hash: "h", data: ["1.png", "2.png"], dataSaver: ["1.jpg", "2.jpg"]))
        XCTAssertEqual(home.pages(isSaving: true).map(\.absoluteString), ["https://a.b/data-saver/h/1.jpg", "https://a.b/data-saver/h/2.jpg"])
        XCTAssertEqual(home.pages(isSaving: false).map(\.absoluteString), ["https://a.b/data/h/1.png", "https://a.b/data/h/2.png"])
        let broken = AtHome(baseUrl: "https://a.b", chapter: .init(hash: "h", data: ["1.png", "2.png"], dataSaver: ["1.jpg"]))
        XCTAssertEqual(broken.pages(isSaving: true).first?.absoluteString, "https://a.b/data/h/1.png")
    }

    func testThemesComeFirstWhenLookingForSimilarComics() throws {
        let json = """
        {"data":{"id":"a1","relationships":[],"attributes":{"title":{"en":"A"},"tags":[
        {"id":"g","attributes":{"name":{"en":"Action"},"group":"genre"}},
        {"id":"f","attributes":{"name":{"en":"Long Strip"},"group":"format"}},
        {"id":"t","attributes":{"name":{"en":"Time Travel"},"group":"theme"}}]}}}
        """
        let answer = try JSONDecoder().decode(ItemResponse<MangaData>.self, from: Data(json.utf8))
        XCTAssertEqual(answer.data.subjects, ["t", "g"])
    }
}

final class RecommendationsTests: XCTestCase {
    private func answer(_ media: [String]) throws -> Recommendations.Answer {
        let json = #"{"data":{"Page":{"media":["# + media.joined(separator: ",") + "]}}}"
        return try JSONDecoder().decode(Recommendations.Answer.self, from: Data(json.utf8))
    }

    private func media(_ id: Int, _ name: String, format: String = "MANGA", isAdult: Bool = false, votes: [String] = []) -> String {
        """
        {"id":\(id),"type":"MANGA","format":"\(format)","isAdult":\(isAdult),"title":{"english":"\(name)","native":null},
        "synonyms":[],"recommendations":{"nodes":[\(votes.joined(separator: ","))]}}
        """
    }

    private func vote(_ rating: Int, _ media: String) -> String { "{\"rating\":\(rating),\"mediaRecommendation\":\(media)}" }

    func testTheMostVotesComeFirstWithoutNovels() throws {
        let votes = [
            vote(5, media(11, "Few")),
            vote(90, media(12, "Many")),
            vote(50, media(13, "Novel", format: "NOVEL")),
            vote(40, media(14, "Adult", isAdult: true)),
            vote(-2, media(15, "Bad")),
            vote(3, "null"),
        ]
        let found = try answer([
            media(1, "Hero", format: "NOVEL", votes: [vote(1, media(16, "Wrong"))]),
            media(2, "Hero Academy", votes: [vote(1, media(17, "Wrong too"))]),
            media(3, "Hero!", votes: votes),
        ])
        XCTAssertEqual(Recommendations.choose(found, id: nil, names: ["hero"]).map(\.id), [12, 11])
        XCTAssertEqual(Recommendations.choose(found, id: 2, names: ["hero"]).map(\.id), [17])
        XCTAssertEqual(Recommendations.choose(found, id: nil, names: ["Other"]), [])
    }

    private func comic(_ title: String, links: String) throws -> MangaData {
        let json = """
        {"id":"a","relationships":[],"attributes":{"title":{"en":"\(title)"},"altTitles":[{"id":"Lain"}],"links":\(links)}}
        """
        return try JSONDecoder().decode(MangaData.self, from: Data(json.utf8))
    }

    func testAComicFitsByItsNumberOrElseByItsName() throws {
        let title = Recommendations.Title(id: 7, names: ["Solo Leveling"])
        XCTAssertTrue(title.fits(try comic("Anything", links: "{\"al\":\"7\"}")))
        XCTAssertFalse(title.fits(try comic("Solo Leveling", links: "{\"al\":\"8\"}")))
        XCTAssertTrue(title.fits(try comic("SOLO-leveling", links: "[]")))
        XCTAssertFalse(title.fits(try comic("Solo Leveling: Ragnarok", links: "null")))
        XCTAssertTrue(Recommendations.Title(id: 1, names: ["lain"]).fits(try comic("X", links: "{}")))
    }

    func testReadsASyncFileWrittenByAndroid() throws {
        let json = """
        {"app":"Yoruna iPhone","version":1,"entries":[{"manga":{"id":"m","origin":"mangaDex","title":"T","author":"",
        "summary":"","status":"","tags":[]},"isSaved":true,"readChapters":["a"],"pages":{"b":3},"lastChapter":{"id":"b",
        "number":"2","title":"","language":"id","group":""},"lastRead":8.0E8,"localChapters":[],"savedChange":7.9E8,
        "readChanges":{"a":7.95E8}}]}
        """
        let entry = try XCTUnwrap(SyncFile(data: Data(json.utf8)).entries.first)
        XCTAssertTrue(entry.isSaved)
        XCTAssertEqual(entry.pages, ["b": 3])
        XCTAssertEqual(entry.lastRead, Date(timeIntervalSinceReferenceDate: 8.0e8))
    }
}
