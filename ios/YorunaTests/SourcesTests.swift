import XCTest
@testable import Yoruna

/// Runs the real `engine.js` in the app with made-up pages, so nothing here needs the internet.
@MainActor
final class SourcesTests: XCTestCase {
    private nonisolated static let home = "https://uji.test"
    private let site = #"[{"id":"id.uji","name":"Uji","lang":"id","url":"https://uji.test","kind":"MangaThemesia"}]"#

    private nonisolated static let pages = [
        "/manga/?page=1&order=popular": """
        <div class="listupd"><div class="bs"><div class="bsx"><a href="https://uji.test/manga/hujan/" title="Hujan Malam">
        <img src="/hujan.jpg"></a></div></div></div><div class="pagination"><a class="next">Next</a></div>
        """,
        "/manga/hujan/": """
        <div class="bigcontent"><h1 class="entry-title">Hujan Malam</h1><div class="desc">Cerita hujan.</div>
        <div class="tsinfo"><div class="imptdt">Status <i>Ongoing</i></div></div></div>
        <div id="chapterlist"><ul><li><a href="https://uji.test/hujan-12-5/"><span class="chapternum">Chapter 12.5: Banjir</span>
        <span class="chapterdate">March 4, 2025</span></a></li></ul></div>
        """,
        "/hujan-12-5/": #"<div id="readerarea"><img src="https://uji.test/1.jpg"><img src="https://uji.test/2.jpg"></div>"#,
    ]

    private nonisolated static func answer(_ request: WebRequest) async -> WebAnswer {
        let path = String(request.url.dropFirst(home.count))
        if let page = pages[path] { return WebAnswer(status: 200, url: request.url, body: page) }
        return WebAnswer(status: path.contains("robot") ? 403 : 404, url: request.url)
    }

    /// The app reads this list first when it was kept by the same version.
    private func sites(load: @escaping WebEngine.Loader) throws -> WebSites {
        let kept = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString).json")
        try Data(site.utf8).write(to: kept)
        let store = UserDefaults(suiteName: UUID().uuidString)!
        store.set(AppUpdate.installedVersion, forKey: "sitesFor")
        return WebSites(store: store, fresh: kept, load: load)
    }

    func testAComicIsFoundOpenedAndRead() async throws {
        let sites = try sites { await Self.answer($0) }
        XCTAssertEqual(sites.all.map(\.id), ["id.uji"])
        let list = try await sites.list(sites.all[0], order: .popular, text: "", page: 1)
        XCTAssertTrue(list.hasMore)
        let comic = try XCTUnwrap(list.mangas.first)
        XCTAssertEqual(comic.id, "web:id.uji:/manga/hujan/")
        XCTAssertEqual(comic.siteID, "id.uji")
        XCTAssertEqual(comic.address, "/manga/hujan/")

        let opened = try await sites.open(comic)
        XCTAssertEqual(opened.manga.id, comic.id)
        XCTAssertEqual(opened.manga.status, "Berjalan")
        XCTAssertEqual(opened.manga.coverURL, comic.coverURL)
        let chapter = try XCTUnwrap(opened.chapters.first)
        XCTAssertEqual(chapter.name, "Bab 12.5: Banjir")
        XCTAssertNotNil(chapter.date)

        let pages = try await sites.pages(of: chapter, in: comic)
        XCTAssertEqual(pages.count, 2)
        let request = try XCTUnwrap(pages.first).pictureRequest
        XCTAssertEqual(request.url?.absoluteString, "https://uji.test/1.jpg")
        XCTAssertEqual(request.value(forHTTPHeaderField: "Referer")?.hasPrefix("https://uji.test/"), true)
        let page = await sites.page(of: comic)
        XCTAssertEqual(page?.absoluteString, "https://uji.test/manga/hujan/")
    }

    func testAFailureSaysWhatToDo() async throws {
        func problem(_ address: String, _ load: @escaping WebEngine.Loader) async throws -> WebSiteError? {
            do {
                _ = try await sites(load: load).open(Manga(id: "web:id.uji:\(address)", origin: .web, title: "X"))
                return nil
            } catch { return error as? WebSiteError }
        }
        let robot = try await problem("/robot/") { await Self.answer($0) }
        XCTAssertEqual(robot, WebSiteError(kind: .browser, detail: robot?.detail ?? "", site: "Uji"))
        XCTAssertEqual(robot?.isHelpedByVisit, true)
        let gone = try await problem("/hilang/") { await Self.answer($0) }
        XCTAssertEqual(gone?.kind, .http)
        let offline = try await problem("/manga/hujan/") { _ in WebAnswer(error: "-1009") }
        XCTAssertEqual(offline?.kind, .offline)
        let unknown = try sites { await Self.answer($0) }
        do {
            _ = try await unknown.open(Manga(id: "web:id.lain:/a/", origin: .web, title: "X"))
            XCTFail("There is no such site")
        } catch { XCTAssertEqual((error as? WebSiteError)?.kind, .missing) }
    }

    func testTheListOfTheAppCanBeRead() throws {
        let url = try XCTUnwrap(Bundle.main.url(forResource: "sites", withExtension: "json"))
        let sites = WebSites.read(try String(contentsOf: url, encoding: .utf8))
        XCTAssertGreaterThan(sites.count, 100)
        XCTAssertEqual(Set(sites.map(\.id)).count, sites.count)
        XCTAssertNotNil(Bundle.main.url(forResource: "engine", withExtension: "js"))
    }

    func testTheNameOfAChapterLosesItsNumber() {
        XCTAssertEqual(WebData.Part.rest(of: "Naruto Chapter 12: Hujan", title: "Naruto"), "Hujan")
        XCTAssertEqual(WebData.Part.rest(of: "Vol. 2 Ch. 12.5 - Angin", title: "Uji"), "Angin")
        XCTAssertEqual(WebData.Part.rest(of: "Chapter 7", title: "Uji"), "")
        let id = WebData.Part.id("id.uji:/a/")
        XCTAssertEqual(id.count, 36)
        XCTAssertFalse(id.contains("/"))
    }

    func testCookiesOnlyGoToTheirOwnSite() {
        XCTAssertTrue(SiteSheet.isFor("www.uji.test", ".uji.test"))
        XCTAssertTrue(SiteSheet.isFor("uji.test", "uji.test"))
        XCTAssertFalse(SiteSheet.isFor("bukanuji.test", "uji.test"))
        XCTAssertFalse(SiteSheet.isFor("uji.test", ""))
    }

    func testReleaseNotesEndBeforeTheInstallPart() {
        let body = "Halo\n\n## Baru\n- **Satu** hal\n* `Dua`\n\n## Cara pasang\n- Unduh"
        XCTAssertEqual(ReleaseNotes.points(in: body), ["Satu hal", "Dua"])
        XCTAssertEqual(ReleaseNotes.all.first?.version, AppUpdate.installedVersion)
    }
}
