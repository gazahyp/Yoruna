package eu.kanade.tachiyomi.ui.reader.translate

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ComicLanguageTest {

    @Test
    fun `The choice of the user comes first, then the chapter, then the source`() {
        ComicLanguage.find("zh", "[ko] Group", "en") shouldBe "zh"
        ComicLanguage.find("", "[ko] Group", "en") shouldBe "ko"
        ComicLanguage.find("", "[es-la] Group", "all") shouldBe "es-la"
        ComicLanguage.find("", "Group", "ja") shouldBe "ja"
        ComicLanguage.find("", null, "all") shouldBe null
        ComicLanguage.find("", "[Best] Group", "other") shouldBe null
    }

    @Test
    fun `Letters that cannot be read are refused`() {
        ComicLanguage.scriptOf("zh-hk") shouldBe Script.CHINESE
        ComicLanguage.scriptOf("id") shouldBe Script.LATIN
        shouldThrow<UnreadableLanguageException> { ComicLanguage.scriptOf("ru") }
        ComicLanguage.isReadable("th") shouldBe false
    }

    @Test
    fun `Chinese is not taken for Japanese`() {
        fun best(text: String) = Script.entries.maxBy { ComicLanguage.score(it, text) }
        best("你怎么在这里我等你很久了") shouldBe Script.CHINESE
        best("どうしてここにいるの待っていた") shouldBe Script.JAPANESE
        best("왜 여기 있어") shouldBe Script.KOREAN
        best("Why are you here") shouldBe Script.LATIN
    }

    @Test
    fun `Answers of the online translator are read in order`() {
        OnlineTranslator.parse("""["Halo \"dunia\"","Apa & siapa?"]""") shouldBe
            listOf("Halo \"dunia\"", "Apa & siapa?")
        OnlineTranslator.parse("""[["Halo","en"],["Ya","ja"]]""") shouldBe listOf("Halo", "Ya")
    }

    @Test
    fun `Long pages are split without losing a text`() {
        val texts = List(10) { "$it".repeat(1000) }
        val parts = OnlineTranslator.split(texts)
        parts.flatten() shouldBe texts
        parts.all { part -> part.sumOf { it.length } <= 3000 } shouldBe true
        OnlineTranslator.code("zh-hk") shouldBe "zh-TW"
        OnlineTranslator.code("es-la") shouldBe "es"
    }
}
