package eu.kanade.tachiyomi.ui.reader.translate

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class SecondReadingTest {

    @Test
    fun `Spaces and marks that were overlooked are added`() {
        SecondReading.merge("MEEK SOI THINK SHE'D GIVE IN", "MEEK SO I THINK SHE'D GIVE IN", null) shouldBe
            "MEEK SO I THINK SHE'D GIVE IN"
        SecondReading.merge("SHE'SA TOUGH ONE.", "SHE'S A TOUGH ONE.", null) shouldBe "SHE'S A TOUGH ONE."
        SecondReading.merge("SHE DOESNT WASTE IT", "SHE DOESN'T WASTE IT", null) shouldBe "SHE DOESN'T WASTE IT"
    }

    @Test
    fun `Other letters need a third reading`() {
        val first = "WHOEVER GETS THE LOWEST BANK"
        val again = "WHOEVER GETS THE LOWEST RANK"
        SecondReading.isInDoubt(first, again) shouldBe true
        SecondReading.merge(first, again, again) shouldBe again
        SecondReading.merge(first, again, first) shouldBe first
        SecondReading.merge(first, again, null) shouldBe first
        SecondReading.merge("STILL DOESNT WASTE WORDS.", "STILL DOESN'T WASTE WORDA.", "WASTE WORDS.") shouldBe
            "STILL DOESN'T WASTE WORDS."
    }

    @Test
    fun `Nothing gets worse`() {
        SecondReading.merge("WHILE YOU'RE HAVING FUN", "WHILE YOURE HAVING FUN", "WHILE YOURE") shouldBe
            "WHILE YOU'RE HAVING FUN"
        SecondReading.merge("DO WE REALLY", "DO WE REALLy", null) shouldBe "DO WE REALLY"
        SecondReading.merge("baronial household's son", "baronial b household's son", null) shouldBe
            "baronial household's son"
        SecondReading.merge("I'M SORRY.", "I'M SORRY", null) shouldBe "I'M SORRY."
        SecondReading.merge("WHAT IS THIS", "GO HOME NOW", "GO HOME NOW") shouldBe "WHAT IS THIS"
        SecondReading.merge("PRAC-\nTICAL?", "PRAC-\nTICAL?", null) shouldBe "PRAC-\nTICAL?"
        SecondReading.isInDoubt("I'M SORRY.", "I'M SORRY") shouldBe false
    }
}
