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
        XCTAssertTrue(app.staticTexts["Komik serupa"].waitForExistence(timeout: 20), "No similar comics")
        sleep(3)
        shot("03-komik-serupa")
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
        // No song is on, and still the icon has to be there and open the music above the comic
        let music = app.buttons["ikon-musik"].firstMatch
        XCTAssertTrue(music.waitForExistence(timeout: 5), "The reader has no music icon")
        music.coordinate(withNormalizedOffset: CGVector(dx: 0.15, dy: 0.5)).tap()
        XCTAssertTrue(app.buttons["Tutup musik"].waitForExistence(timeout: 10), "The music did not open in the reader")
        sleep(10)
        shot("06-musik-di-pembaca")
        app.buttons["Tutup musik"].tap()
        XCTAssertTrue(music.waitForExistence(timeout: 5))
        app.buttons["Tutup"].tap()
        tab("Koleksi")
        XCTAssertTrue(music.waitForExistence(timeout: 5), "The music icon did not come back")
        sleep(2)
        shot("07-koleksi")
        tab("Riwayat")
        sleep(1)
        shot("08-riwayat")
    }

    func testPickASource() {
        tab("Jelajah")
        let source = app.buttons["sumber"]
        XCTAssertTrue(source.waitForExistence(timeout: 10))
        source.tap()
        let field = app.searchFields["Cari sumber"]
        XCTAssertTrue(field.waitForExistence(timeout: 10))
        shot("24-pilih-sumber")
        field.tap()
        field.typeText("Komiku")
        let row = app.buttons.matching(NSPredicate(format: "label BEGINSWITH[c] %@", "Komiku")).firstMatch
        XCTAssertTrue(row.waitForExistence(timeout: 5))
        row.tap()
        // The site itself can refuse the computer that runs this, so the picture only has to be looked at
        _ = app.buttons.matching(identifier: "komik").firstMatch.waitForExistence(timeout: 30)
        sleep(3)
        shot("25-sumber-baru")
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
        // Half of the icon hides at the side after a while
        icon.coordinate(withNormalizedOffset: CGVector(dx: 0.15, dy: 0.5))
            .press(forDuration: 0.1, thenDragTo: app.navigationBars.firstMatch.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)))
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

    func testMusicCard() {
        app.terminate()
        app.launchArguments += ["-ujiLagu", "Fix You", "-musicBubbleX", "1", "-musicBubbleY", "0.6", "-musicLyrics", "NO"]
        app.launch()
        let icon = app.buttons["ikon-musik"]
        XCTAssertTrue(icon.waitForExistence(timeout: 10))
        sleep(6)
        shot("15-ikon-bersembunyi")
        icon.coordinate(withNormalizedOffset: CGVector(dx: 0.15, dy: 0.5)).tap()
        XCTAssertTrue(app.buttons["Ulangi lagu ini"].waitForExistence(timeout: 5))
        sleep(1)
        shot("16-popup-musik")
        app.buttons["Timer tidur"].tap()
        XCTAssertTrue(app.buttons["15 menit"].waitForExistence(timeout: 5))
        app.buttons["15 menit"].tap()
        XCTAssertTrue(app.staticTexts["Berhenti 15 menit lagi"].waitForExistence(timeout: 5))
        sleep(1)
        shot("17-timer-tidur")
        app.buttons["Lirik"].tap()
        sleep(12)
        shot("18-lirik")
        XCTAssertFalse(app.staticTexts["Mencari di lrclib.net…"].exists, "The lyrics never came")
    }

    func testGoalAndSettings() {
        tab("Lainnya")
        let goal = app.descendants(matching: .any)["target-baca"].firstMatch
        XCTAssertTrue(goal.waitForExistence(timeout: 10))
        shot("22-target-baca")
        for index in 1...6 {
            app.swipeUp()
            sleep(1)
            shot("23-pengaturan-\(index)")
        }
    }
}
