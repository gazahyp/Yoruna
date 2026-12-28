package eu.kanade.tachiyomi.ui.reader.translate

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class WordingTest {

    @Test
    fun `Indonesian sounds like people who talk`() {
        Wording.polish("MAYBE YOU CAN", "Mungkin Anda bisa. Saya tidak.", "id") shouldBe "Mungkin kamu bisa. Aku tidak."
        Wording.polish("ARE YOU?", "Anda, karena Anda dan ANDA", "id") shouldBe "Kamu, karena kamu dan KAMU"
        Wording.polish("I LOVE YOU", "Aku sayang kamu", "id") shouldBe "Aku sayang kamu"
        Wording.polish("¿EH? ESPERA", "Hai? Tunggu", "id") shouldBe "Hah? Tunggu"
        Wording.polish("HOLA", "Hai", "id") shouldBe "Hai"
        Wording.polish("WHAT?!", "Apa ?! Tunggu ...", "id") shouldBe "Apa?! Tunggu..."
        Wording.polish("MY LEG", "Kaki saya, bukan kaki Anda", "id") shouldBe "Kakiku, bukan kakimu"
        Wording.polish("Han", "Mereka punya", "id") shouldBe "Han"
        Wording.polish("YOU", "Anda", "ms") shouldBe "Anda"
    }

    @Test
    fun `A lost letter comes loose from the word`() {
        Wording.polish("I got ranked C.", "Aku mendapat peringkatc.", "id") shouldBe "Aku mendapat peringkat C."
        Wording.polish("I got an apple.", "Aku mendapat apel.", "id") shouldBe "Aku mendapat apel."
    }

    @Test
    fun `Nobody becomes a man because of a polite word`() {
        val source = "모리시타 씨 쉬는 날엔"
        Wording.polish(source, "Tuan Morishita, pada hari libur", "id") shouldBe "Morishita, pada hari libur"
        Wording.polish(source, "Mr. Morishita, on days off", "en") shouldBe "Morishita, on days off"
        // A real mister stays one
        Wording.polish("MISTER SMITH", "Tuan Smith", "id") shouldBe "Tuan Smith"
    }
}
