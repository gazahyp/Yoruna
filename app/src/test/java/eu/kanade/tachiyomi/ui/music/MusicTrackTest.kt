package eu.kanade.tachiyomi.ui.music

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class MusicTrackTest {

    @Test
    fun `The answer of the page is read`() {
        val track = MusicTrack.parse(
            """{"title":"Lagu \"A\"","artist":"B","artwork":null,"isPlaying":true,"position":30,"duration":120.5}""",
        )
        track shouldBe MusicTrack("Lagu \"A\"", "B", null, isPlaying = true, position = 30.0, duration = 120.5)
    }

    @Test
    fun `No track or a strange answer gives nothing`() {
        MusicTrack.parse(null).shouldBeNull()
        MusicTrack.parse("null").shouldBeNull()
        MusicTrack.parse("\"hello\"").shouldBeNull()
        MusicTrack.parse("""{"title":""}""").shouldBeNull()
    }

    @Test
    fun `The volume reaches the page as a share`() {
        MusicPlayer.soundScript(100, isRepeating = false, isBlockingAds = true) shouldBe
            "window.__yoruna&&__yoruna.sound(1.0,false,true)"
        MusicPlayer.soundScript(50, isRepeating = true, isBlockingAds = false) shouldBe
            "window.__yoruna&&__yoruna.sound(0.25,true,false)"
        MusicPlayer.soundScript(0, isRepeating = false, isBlockingAds = true) shouldBe
            "window.__yoruna&&__yoruna.sound(0.0,false,true)"
    }

    @Test
    fun `Progress stays within the bar`() {
        MusicTrack("A", position = 30.0, duration = 120.0).progress shouldBe 0.25f
        MusicTrack("A", position = 130.0, duration = 120.0).progress shouldBe 1f
        MusicTrack("A", position = 30.0, duration = 0.0).progress shouldBe 0f
    }
}
