import XCTest

/// Walks through the app as a reader would and keeps a picture of every screen.
final class ScreensTest: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() {
        continueAfterFailure = false
        app.launchArguments = ["-AppleLanguages", "(id)", "-AppleLocale", "id_ID"]
        app.launch()
    }

    private func shot(_ name: String) {
        let picture = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        picture.name = name
        picture.lifetime = .keepAlways
        add(picture)
    }

    private func tab(_ name: String) { app.tabBars.buttons[name].tap() }

    func testReadAChapter() {
        shot("01-koleksi-kosong")
        tab("Jelajah")
        let tiles = app.buttons.matching(identifier: "komik")
        XCTAssertTrue(tiles.firstMatch.waitForExistence(timeout: 40), "Browse shows no comics")
        sleep(4)
        shot("02-jelajah")
        // The publishers of some popular comics have closed them
        let read = app.buttons["Baca"]
        for index in 0..<6 {
            tiles.element(boundBy: index).tap()
            if read.waitForExistence(timeout: 15) { break }
            shot("02-tanpa-bab-\(index)")
            app.navigationBars.buttons.firstMatch.tap()
            sleep(1)
        }
        XCTAssertTrue(read.exists, "None of the comics has chapters")
        sleep(2)
        app.buttons["Simpan ke koleksi"].tap()
        shot("03-komik")
        read.tap()
        XCTAssertTrue(app.buttons["Gulir otomatis"].waitForExistence(timeout: 30))
        sleep(6)
        shot("04-pembaca")
        app.buttons["Gulir otomatis"].tap()
        sleep(5)
        shot("05-gulir-otomatis")
        app.tables.firstMatch.tap()
        XCTAssertTrue(app.buttons["Tutup"].waitForExistence(timeout: 5))
        shot("06-setelah-gulir")
        app.buttons["Tutup"].tap()
        tab("Koleksi")
        sleep(2)
        shot("07-koleksi")
        tab("Riwayat")
        sleep(1)
        shot("08-riwayat")
    }

    func testUpdateIcon() {
        app.terminate()
        app.launchArguments += ["-ujiVersi", "v9.9.9"]
        app.launch()
        XCTAssertTrue(app.descendants(matching: .any)["ikon-update"].firstMatch.waitForExistence(timeout: 10))
        shot("20-ikon-update")
        tab("Lainnya")
        sleep(1)
        shot("21-lainnya-update")
    }

    func testMusicAndThemes() {
        tab("Lainnya")
        sleep(1)
        shot("10-lainnya")
        app.buttons["Lautan"].tap()
        sleep(1)
        shot("11-tema-lautan")
        let icon = app.buttons["ikon-musik"]
        XCTAssertTrue(icon.exists)
        let before = icon.frame
        icon.press(forDuration: 0.1, thenDragTo: app.navigationBars.firstMatch)
        sleep(1)
        XCTAssertLessThan(icon.frame.midY, before.midY - 100, "The music icon did not move")
        shot("12-ikon-digeser")
        icon.tap()
        XCTAssertTrue(app.buttons["Tutup musik"].waitForExistence(timeout: 10))
        sleep(15)
        shot("13-musik")
        app.buttons["Tutup musik"].tap()
        sleep(1)
        shot("14-musik-ditutup")
    }
}
