package mihon.feature.library

import io.kotest.matchers.shouldBe
import mihon.domain.library.model.search.QueryNode
import org.junit.jupiter.api.Test

class TypoSearchTest {

    private fun finds(query: String, title: String): Boolean? = QueryNode.from(query).toTypoSearch()?.matches(title)

    @Test
    fun `Finds a title with swapped, missing, or wrong letters`() {
        finds("naurto", "Naruto") shouldBe true
        finds("one pece", "One Piece") shouldBe true
        finds("jujutsu kaisan", "Jujutsu Kaisen") shouldBe true
        finds("the begining after the end", "The Beginning After the End") shouldBe true
    }

    @Test
    fun `Finds a title with other spaces, signs, or accents`() {
        finds("onepice", "One Piece") shouldBe true
        finds("one punch man", "Onepunch-Man") shouldBe true
        finds("rezero", "Re:ZERO") shouldBe true
        finds("cafe", "Café Terrace") shouldBe true
    }

    @Test
    fun `Finds a title while its last word is still being typed`() {
        finds("solo levl", "Solo Leveling") shouldBe true
        finds("onepie", "One Piece") shouldBe true
        finds("levl solo", "Solo Leveling") shouldBe false
    }

    @Test
    fun `Does not find other titles`() {
        finds("naruto", "Bleach") shouldBe false
        finds("solo leveling", "Solo Max-Level Newbie") shouldBe false
        finds("one", "On the Way") shouldBe false
    }

    @Test
    fun `Takes queries with fields or excluded words literally`() {
        finds("author:oda", "One Piece") shouldBe null
        finds("piece -one", "One Piece") shouldBe null
        finds("???", "One Piece") shouldBe null
    }
}
