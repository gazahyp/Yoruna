package eu.kanade.tachiyomi.ui.reader.translate

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class PageTextsTest {

    private val first = BubbleText(100, 100, 300, 200, "one", "satu")
    private val second = BubbleText(600, 1000, 900, 1200, "two", "dua")
    private val page = PageTexts(1000, 1500, listOf(first, second))

    @Test
    fun `The bubble under a finger is found`() {
        page.at(PagePoint(200f, 150f, 1000, 1500), isCropped = false) shouldBe first
        page.at(PagePoint(590f, 1100f, 1000, 1500), isCropped = false) shouldBe second
        page.at(PagePoint(450f, 600f, 1000, 1500), isCropped = false) shouldBe null
        page.at(PagePoint(0f, 0f, 0, 0), isCropped = false) shouldBe null
    }

    @Test
    fun `The page can be shown smaller`() {
        page.at(PagePoint(375f, 550f, 500, 750), isCropped = false) shouldBe second
    }

    @Test
    fun `Empty borders can be gone`() {
        page.at(PagePoint(150f, 100f, 900, 1400), isCropped = true) shouldBe first
        page.at(PagePoint(700f, 1050f, 900, 1400), isCropped = true) shouldBe second
    }
}
