package eu.kanade.tachiyomi.ui.music

import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class LyricsTest {

    @Test
    fun `Lines with times are read in order`() {
        val lyrics = Lyrics.parseSynced("[ar:A]\n[00:12.50]Satu\n[00:20.00][01:05.25]Ulang\n[00:30.10]\nTanpa waktu")!!
        lyrics.lines shouldBe listOf(
            LyricLine("Satu", 12.5),
            LyricLine("Ulang", 20.0),
            LyricLine("♪", 30.1),
            LyricLine("Ulang", 65.25),
        )
        lyrics.lineAt(3.0) shouldBe -1
        lyrics.lineAt(12.5) shouldBe 0
        lyrics.lineAt(25.0) shouldBe 1
        lyrics.lineAt(500.0) shouldBe 3
    }

    @Test
    fun `An offset moves every line`() {
        Lyrics.parseSynced("[offset:+500]\n[00:01.00]A")!!.lines.single().time shouldBe 0.5
    }

    @Test
    fun `Text without times has no current line`() {
        val lyrics = Lyrics.parsePlain("Satu\n\n Dua ")!!
        lyrics.lines.map { it.text } shouldBe listOf("Satu", "Dua")
        lyrics.isSynced shouldBe false
        lyrics.lineAt(10.0) shouldBe -1
        Lyrics.parsePlain(" \n").shouldBeNull()
        Lyrics.parseSynced("Satu").shouldBeNull()
    }

    @Test
    fun `The search leaves out what isn't part of the name`() {
        LyricsSource.cleanTitle("Yellow (Official Video)") shouldBe "Yellow"
        LyricsSource.cleanTitle("Hati-Hati di Jalan [Official Lyric Video]") shouldBe "Hati-Hati di Jalan"
        LyricsSource.cleanTitle("Clocks (Deliverance)") shouldBe "Clocks (Deliverance)"
        LyricsSource.mainArtist("Coldplay & BTS") shouldBe "Coldplay"
        LyricsSource.mainArtist("Tulus, Raisa") shouldBe "Tulus"
        LyricsSource.mainArtist("Sheila On 7") shouldBe "Sheila On 7"
    }

    @Test
    fun `Times only count for the same recording`() {
        val live = LyricsSource.Answer(300.0, "Live", "[00:01.00]Live")
        val studio = LyricsSource.Answer(267.0, "Studio", "[00:01.00]Studio")
        LyricsSource.best(listOf(live, studio), 268.0)!!.lines shouldBe listOf(LyricLine("Studio", 1.0))
        LyricsSource.best(listOf(live), 268.0)!!.lines shouldBe listOf(LyricLine("Live"))
        LyricsSource.best(emptyList(), 268.0).shouldBeNull()
    }

    @Test
    fun `The sleep timer stops the music`() {
        val after = SleepTimer.After(15, end = 900_000)
        after.stopsIn(null, 899_999).shouldBeNull()
        after.stopsIn(null, 900_000) shouldBe 0.0
        after.minutesLeft(0) shouldBe 15
        after.minutesLeft(840_001) shouldBe 1

        val song = SleepTimer.EndOfSong("A")
        val track = MusicTrack("A", isPlaying = true, position = 10.0, duration = 100.0)
        song.stopsIn(track, 0).shouldBeNull()
        song.stopsIn(track.copy(position = 98.0), 0)!!.shouldBe(1.7 plusOrMinus 0.01)
        song.stopsIn(track.copy(position = 99.9), 0) shouldBe 0.0
        song.stopsIn(track.copy(title = "B"), 0) shouldBe 0.0
    }
}
