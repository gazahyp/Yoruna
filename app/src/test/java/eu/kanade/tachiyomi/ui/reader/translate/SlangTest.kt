package eu.kanade.tachiyomi.ui.reader.translate

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class SlangTest {

    @Test
    fun `Spoken words are written out`() {
        Slang.expand("I'm gonna go, wanna come?") shouldBe "I'm going to go, want to come?"
        Slang.expand("Gimme that") shouldBe "Give me that"
        Slang.expand("C’mon, get 'em!") shouldBe "Come on, get them!"
        Slang.expand("Yakuza in Kenya") shouldBe "Yakuza in Kenya"
    }

    @Test
    fun `Stutter goes, other hyphens stay`() {
        Slang.expand("W-what?! I-I don't know") shouldBe "What?! I don't know"
        Slang.expand("Th-that") shouldBe "That"
        Slang.expand("An S-rank semi-final, T-shirt") shouldBe "An S-rank semi-final, T-shirt"
    }

    @Test
    fun `A text falls apart into sentences`() {
        Slang.sentences("Hey! Where are you... going? I see.") shouldBe
            listOf("Hey!", "Where are you... going?", "I see.")
        Slang.sentences("Hello") shouldBe listOf("Hello")
    }
}
