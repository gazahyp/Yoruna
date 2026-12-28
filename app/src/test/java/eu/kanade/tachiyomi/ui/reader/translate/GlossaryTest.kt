package eu.kanade.tachiyomi.ui.reader.translate

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class GlossaryTest {

    private val glossary = Glossary(Glossary.parse("Shadow\nDark Lord = Raja Iblis\nLord = Tuan\n影 = Kage"))

    @Test
    fun `Words are found as a whole and the longest goes first`() {
        glossary.replace("The DARK LORD and shadow.") shouldBe "The Raja Iblis and Shadow."
        glossary.replace("Shadows of a warlord") shouldBe "Shadows of a warlord"
        glossary.replace("Shadow's lord") shouldBe "Shadow's Tuan"
        glossary.replace("俺は影だ") shouldBe "俺はKageだ"
        glossary.isIn("Overshadow") shouldBe false
        Glossary(emptyList()).replace("Shadow") shouldBe "Shadow"
    }

    @Test
    fun `The translator gets marked words and gives text back`() {
        glossary.mark("A < B,\nShadow!") shouldBe """A &lt; B,<br><span translate="no">Shadow</span>!"""
        Glossary.unmark(
            """Kemana,<br> kawan? Aku <span translate="no">Shadow</span> ! &lt;3 &amp; &#39;ya&#39;""",
        ) shouldBe
            "Kemana,\nkawan? Aku Shadow! <3 & 'ya'"
        Glossary.unmark("""<span translate="no">Shadow</span> -san""") shouldBe "Shadow-san"
        Glossary.unmark("""<span translate="no">Shadow</span> datang""") shouldBe "Shadow datang"
    }

    @Test
    fun `Entries survive being saved`() {
        var entries = Glossary.with(emptyList(), " Cid ", "")
        entries = Glossary.with(entries, "mana = x", "energi\nsihir")
        entries = Glossary.with(entries, "CID", "Sid")
        entries shouldBe listOf(Glossary.Entry("mana x", "energi sihir"), Glossary.Entry("CID", "Sid"))
        Glossary.parse(Glossary.format(entries)) shouldBe entries
        Glossary.with(entries, " ", "x") shouldBe entries
    }
}
