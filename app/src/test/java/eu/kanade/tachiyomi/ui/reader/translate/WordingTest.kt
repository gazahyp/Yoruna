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

    @Test
    fun `Sayings do not go word by word`() {
        Wording.polish("LET'S CALL IT A DAY.", "Anggap saja ini sehari.", "id") shouldBe "Cukup sampai di sini dulu."
        Wording.polish("THAT WAS CLOSE!", "Itu sudah dekat!", "id") shouldBe "Nyaris saja!"
        Wording.polish("SO WHAT?", "Jadi apa?", "id") shouldBe "Terus kenapa?"
        Wording.polish("어쩔 수 없지…", "Saya tidak bisa menahannya...", "id") shouldBe "Mau bagaimana lagi..."
        Wording.polish("SO WHAT? HE IS OLD.", "Jadi apa? Dia sudah tua.", "id") shouldBe "Terus kenapa? Dia sudah tua."
        Wording.polish("SO WHAT IS IT?", "Jadi apa itu?", "id") shouldBe "Jadi apa itu?"
        Wording.polish("SO WHAT?", "¿Y qué?", "es") shouldBe "¿Y qué?"
    }

    @Test
    fun `Stiff words become natural ones`() {
        Wording.polish("Are you sure?", "Apakah Anda yakin?", "id") shouldBe "Kamu yakin?"
        Wording.polish("I wonder if he comes", "Aku tidak tahu apakah dia datang", "id") shouldBe
            "Aku tidak tahu apa dia datang"
        Wording.polish("What are you doing here?!", "Apa yang kamu lakukan di sini?!", "id") shouldBe
            "Kamu sedang apa di sini?!"
        Wording.polish("As expected of the hero", "Seperti yang diharapkan dari pahlawan", "id") shouldBe
            "Memang pahlawan"
        Wording.polish("I trust you.", "Aku mempercayai kamu.", "id") shouldBe "Aku mempercayaimu."
        Wording.polish("They and you", "Mereka kamu.", "id") shouldBe "Mereka kamu."
        Wording.polish("형, 가자", "Saudaraku, ayo pergi", "id") shouldBe "Kak, ayo pergi"
    }

    @Test
    fun `Friends talk like friends when that is on`() {
        Wording.polish("x", "Aku tidak tahu bagaimana.", "id", casual = true) shouldBe "Aku nggak tahu gimana."
        Wording.polish("x", "Tidak!", "id", casual = true) shouldBe "Tidak!"
        Wording.polish("x", "Yang Mulia, aku tidak tahu.", "id", casual = true) shouldBe "Yang Mulia, aku tidak tahu."
        Wording.polish("x", "Aku tidak tahu.", "id") shouldBe "Aku tidak tahu."
    }

    @Test
    fun `Comic talk keeps its meaning`() {
        Wording.polish("DROP DEAD!", "Jatuh mati!", "id") shouldBe "Mati saja kau!"
        Wording.polish("いい加減にしろ！", "Jangan khawatir!", "id") shouldBe "Sudah cukup!"
        Wording.polish("가만 안 둬!", "Jangan tinggalkan aku sendiri!", "id") shouldBe "Awas kau nanti!"
        Wording.polish("お兄ちゃん、起きて！", "Saudaraku, bangun!", "id") shouldBe "Kak, bangun!"
        Wording.polish("お兄ちゃんが来た。", "Saudaraku datang.", "id") shouldBe "Saudaraku datang."
        Wording.polish("Where is he?", "Dimana dia?", "id") shouldBe "Di mana dia?"
    }

    @Test
    fun `A sentence starts with a large letter`() {
        Wording.polish("I WILL GO!", "aku akan pergi!", "id") shouldBe "Aku akan pergi!"
        Wording.polish("「行く。」".trim('「', '」'), "aku pergi.", "id") shouldBe "Aku pergi."
        Wording.polish("...and then?", "...lalu?", "id") shouldBe "...lalu?"
        Wording.polish("and then.", "lalu.", "id") shouldBe "lalu."
    }
}
