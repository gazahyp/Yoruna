package eu.kanade.presentation.webview

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class WebFullScreenTest {

    private var time = 1_000L
    private val fullScreen = WebFullScreen { time }

    private fun scroll(top: Float, change: Float, isLong: Boolean = true): Boolean {
        fullScreen.onScroll(top, change, isLong)
        return fullScreen.isOn
    }

    @Test
    fun `Bars go away while reading and come back on the way up`() {
        scroll(50f, 50f) shouldBe false
        scroll(100f, 50f) shouldBe true
        // The page moves by itself because it is higher now
        scroll(20f, -80f) shouldBe true
        time += 1_000
        scroll(500f, 100f) shouldBe true
        scroll(470f, -30f) shouldBe true
        scroll(430f, -40f) shouldBe false
    }

    @Test
    fun `The top of a page always has its bars`() {
        scroll(100f, 100f) shouldBe true
        scroll(0f, -100f) shouldBe false
    }

    @Test
    fun `A short page keeps them`() {
        scroll(100f, 100f, isLong = false) shouldBe false
    }

    @Test
    fun `Scrolling does not end the full screen that was asked for`() {
        fullScreen.isPinned = true
        scroll(0f, -100f) shouldBe true
        fullScreen.isPinned = false
        fullScreen.isOn shouldBe false
    }
}
