import UIKit
import XCTest
import ZIPFoundation
@testable import Yoruna

final class YorunaTests: XCTestCase {
    func testFileNamesAreSplitIntoSeriesAndNumber() {
        let cases = [
            ("One Piece 012.cbz", "One Piece", "12"),
            ("One_Piece - Chapter 12.5 (id).cbz", "One Piece", "12.5"),
            ("Naruto Vol. 3.zip", "Naruto", "3"),
            ("Solo Bab 7.cbz", "Solo", "7"),
            ("Tanpa Angka.cbz", "Tanpa Angka", ""),
            ("2001.cbz", "2001", ""),
        ]
        for (file, series, number) in cases {
            let result = Files.split(fileName: file)
            XCTAssertEqual(result.series, series, file)
            XCTAssertEqual(result.number, number, file)
        }
    }

    func testOnlyANewerVersionIsAnUpdate() {
        XCTAssertTrue(AppUpdate.isNewer("1.0.10", than: "1.0.9"))
        XCTAssertTrue(AppUpdate.isNewer("1.1.0", than: "1.0.9"))
        XCTAssertFalse(AppUpdate.isNewer("1.0.0", than: "1.0.0"))
        XCTAssertFalse(AppUpdate.isNewer("1.0.0", than: "1.1.0"))
    }

    func testReleasesForAndroidOnlyAreSkipped() throws {
        func release(_ version: String, _ file: String) -> String {
            #"{"tag_name":"v\#(version)","html_url":"https://example.com","body":"- Baru","assets":[{"name":"\#(file)","browser_download_url":"https://example.com/\#(file)"}]}"#
        }
        let list = "[\(release("1.6.0", "Yoruna-arm64-v8a.apk")),\(release("1.4.0", "Yoruna.ipa")),\(release("1.5.0", "Yoruna.ipa"))]"
        let releases = try JSONDecoder().decode([AppUpdate.Release].self, from: Data(list.utf8))
        XCTAssertEqual(AppUpdate.newest(in: releases, after: "1.3.0")?.version, "1.5.0")
        XCTAssertNil(AppUpdate.newest(in: releases, after: "1.5.0"))
    }

    func testSummaryIsPlainText() {
        let text = "**Yoru** dan [malam](https://a.b/c).\r\n\r\n---\r\n\r\n- [Trailer](https://a.b)"
        XCTAssertEqual(MangaData.plain(text), "Yoru dan malam.")
    }

    func testMangaWithEmptyDescriptionIsRead() throws {
        let json = """
        {"data":[{"id":"a1","attributes":{"title":{"ja-ro":"Yoru"},"altTitles":[{"en":"Night"}],"description":[],
        "status":"completed","tags":[]},"relationships":[{"type":"cover_art","attributes":{"fileName":"c.jpg"}},
        {"type":"author","attributes":{"name":"Aki"}}]}],"total":1}
        """
        let list = try JSONDecoder().decode(ListResponse<MangaData>.self, from: Data(json.utf8))
        let manga = list.data[0].manga(language: "id")
        XCTAssertEqual(manga.title, "Night")
        XCTAssertEqual(manga.author, "Aki")
        XCTAssertEqual(manga.status, "Tamat")
        XCTAssertEqual(manga.cover, "https://uploads.mangadex.org/covers/a1/c.jpg.512.jpg")
    }

    @MainActor
    func testImportedComicIsKeptAndReadToTheEnd() async throws {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        let store = folder.appendingPathComponent("koleksi.json")
        let library = Library(file: store)
        for number in [2, 1] {
            let file = folder.appendingPathComponent("Komik Uji \(number).cbz")
            let archive = try Archive(url: file, accessMode: .create)
            for page in 0..<3 { try add(picture(height: 60 + CGFloat(page)), named: "isi/h\(page).png", to: archive) }
            try await library.importFiles([file])
        }

        XCTAssertEqual(library.saved.count, 1)
        let entry = library.saved[0]
        let first = entry.localChapters[0]
        XCTAssertEqual(entry.localChapters.map(\.number), ["1", "2"])
        let pages = try await library.pages(of: first, in: entry.manga)
        XCTAssertEqual(pages.count, 3)

        library.remember(page: 1, of: 3, chapter: first, manga: entry.manga)
        XCTAssertEqual(library.page(of: first, in: entry.manga), 1)
        library.remember(page: 2, of: 3, chapter: first, manga: entry.manga)
        XCTAssertTrue(library.isRead(first, of: entry.manga))

        try await Task.sleep(for: .seconds(1))
        XCTAssertEqual(Library(file: store).saved.first?.readChapters, [first.id])
        library.deleteLocal(entry.manga)
        XCTAssertFalse(FileManager.default.fileExists(atPath: pages[0].path))
    }

    @MainActor
    func testArchiveWithoutPicturesIsRefused() async throws {
        let file = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString).cbz")
        try add(Data("halo".utf8), named: "a.txt", to: try Archive(url: file, accessMode: .create))
        let library = Library(file: file.appendingPathExtension("json"))
        do {
            try await library.importFiles([file])
            XCTFail("The archive has no pictures")
        } catch {}
        XCTAssertTrue(library.saved.isEmpty)
    }

    func testPicturesAreMadeSmaller() throws {
        let image = try ImageStore.decode(picture(width: 400, height: 1200), width: 100)
        XCTAssertEqual(image.size.width, 100, accuracy: 1)
        XCTAssertEqual(image.size.height, 300, accuracy: 1)
    }

    private func add(_ data: Data, named name: String, to archive: Archive) throws {
        try archive.addEntry(with: name, type: .file, uncompressedSize: Int64(data.count)) { position, size in
            data.subdata(in: Int(position)..<Int(position) + size)
        }
    }

    private func picture(width: CGFloat = 40, height: CGFloat) -> Data {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        return UIGraphicsImageRenderer(size: CGSize(width: width, height: height), format: format).pngData {
            UIColor.systemTeal.setFill()
            $0.fill(CGRect(x: 0, y: 0, width: width, height: height))
        }
    }
}
