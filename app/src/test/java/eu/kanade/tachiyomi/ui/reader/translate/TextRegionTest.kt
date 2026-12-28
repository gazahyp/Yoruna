package eu.kanade.tachiyomi.ui.reader.translate

import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class TextRegionTest {

    @Test
    fun `Blocks in one bubble are one sentence and other bubbles stay apart`() {
        val regions = listOf(
            TextRegion(100, 130, 200, 150, "YOU GO?", 20),
            TextRegion(100, 100, 200, 120, "WHERE DID", 20),
            TextRegion(500, 100, 600, 120, "HOME", 20),
        )
        val merged = TextRegion.merge(regions, isRightToLeft = false)
        merged shouldHaveSize 2
        val question = merged.first { it.left == 100 }
        question.box shouldBe Box(100, 100, 200, 150)
        question.text shouldBe "WHERE DID YOU GO?"
    }

    @Test
    fun `A block that touches two groups joins them`() {
        val regions = listOf(
            TextRegion(0, 0, 100, 20, "a", 20),
            TextRegion(0, 60, 100, 80, "c", 20),
            TextRegion(0, 30, 100, 50, "b", 20),
        )
        TextRegion.merge(regions, isRightToLeft = false).single().text shouldBe "a b c"
    }

    @Test
    fun `A large sound effect does not join the small text next to it`() {
        val regions = listOf(TextRegion(0, 0, 100, 20, "small", 20), TextRegion(0, 25, 300, 105, "BOOM", 80))
        TextRegion.merge(regions, isRightToLeft = false) shouldHaveSize 2
    }

    @Test
    fun `Blocks that would hide each other become one`() {
        val regions =
            listOf(TextRegion(0, 0, 300, 80, "THE HERO", 40), TextRegion(100, 70, 200, 90, "DID IT AGAIN", 20))
        TextRegion.merge(regions, isRightToLeft = false).single().text shouldBe "THE HERO DID IT AGAIN"
    }

    @Test
    fun `Wide lines are one sentence and the bubble next to it stays apart`() {
        // Measured on a real page
        val regions = listOf(
            TextRegion(321, 890, 377, 930, "ARE", 40),
            TextRegion(279, 952, 422, 986, "YOU EVEN", 34),
            TextRegion(276, 1011, 424, 1045, "LISTENING", 34),
            TextRegion(293, 1068, 408, 1103, "TO ME?", 35),
        )
        TextRegion.merge(regions, isRightToLeft = false).single().text shouldBe "ARE YOU EVEN LISTENING TO ME?"

        val left = TextRegion(669, 917, 823, 1054, "ALL YOU DO", 22)
        val right = TextRegion(850, 917, 979, 1009, "AND YET YOU", 22)
        TextRegion.merge(listOf(left, right), isRightToLeft = false) shouldHaveSize 2
    }

    @Test
    fun `Lines of bubbles that reach into each other are not mixed up`() {
        val regions = listOf(
            TextRegion(0, 0, 180, 20, "ONE", 20),
            TextRegion(0, 35, 100, 55, "TWO", 20),
            TextRegion(0, 70, 100, 90, "THREE", 20),
            TextRegion(120, 45, 220, 65, "FOUR", 20),
            TextRegion(120, 80, 220, 100, "FIVE", 20),
        )
        TextRegion.merge(regions, isRightToLeft = false).single().text shouldBe "ONE TWO THREE FOUR FIVE"
    }

    @Test
    fun `The covered places of two texts do not touch`() {
        val first = TextRegion(0, 0, 100, 40, "a", 40)
        val second = TextRegion(0, 50, 100, 90, "b", 40)
        first.margin(listOf(first, second)) shouldBe 5f
        first.margin(listOf(first)) shouldBe 12f
    }

    @Test
    fun `Japanese columns are read from the right`() {
        val regions = listOf(
            TextRegion(0, 0, 20, 100, "行くの", 20),
            TextRegion(30, 0, 50, 100, "どこへ", 20),
        )
        TextRegion.merge(regions, isRightToLeft = true).single().text shouldBe "どこへ行くの"
    }

    @Test
    fun `Lines become one sentence`() {
        TextRegion.clean("I UNDER-\nSTAND\nYOU", hasSpaces = true) shouldBe "I UNDERSTAND YOU"
        TextRegion.clean("どこ\nへ 行く", hasSpaces = false) shouldBe "どこへ行く"
    }

    @Test
    fun `Capitals become a normal sentence`() {
        TextRegion.lowerCapitals("WHERE ARE YOU? I AM HERE.") shouldBe "Where are you? I am here."
        TextRegion.lowerCapitals("Where is Tom?") shouldBe "Where is Tom?"
        TextRegion.lowerCapitals("OK") shouldBe "OK"
        TextRegion.lowerCapitals("I GOT RANKED C.", isEnglish = true) shouldBe "I got ranked C."
        TextRegion.lowerCapitals("B'S ARE FOR AN S-RANK", isEnglish = true) shouldBe "B's are for an S-rank"
        TextRegion.lowerCapitals("THIS IS A TEST", isEnglish = true) shouldBe "This is a test"
    }

    @Test
    fun `The small kana next to a word are not read as words`() {
        val word = TextRegion(100, 0, 140, 200, "漢字", 40)
        val reading = TextRegion(142, 0, 158, 200, "かんじ", 16)
        val other = TextRegion(300, 0, 340, 200, "です", 40)
        TextRegion.withoutReadings(listOf(word, reading, other)).map { it.text } shouldBe listOf("漢字", "", "です")
    }

    @Test
    fun `Pieces at the same height are read from the left`() {
        val regions = listOf(TextRegion(110, 0, 200, 20, "THERE", 20), TextRegion(0, 4, 100, 24, "HELLO", 20))
        TextRegion.merge(regions, isRightToLeft = false).single().text shouldBe "HELLO THERE"
    }

    @Test
    fun `Two texts in one bubble do not get the same room`() {
        val width = 400
        val page = IntArray(width * 800) { index ->
            val x = index % width
            val y = index / width
            if (x in setOf(20, 380) || y in setOf(20, 280) || x !in 20..380 || y !in 20..280) BLACK else WHITE
        }
        val finder = finder(page, width)
        val one = TextRegion(200, 80, 340, 100, "ONE", 20)
        val two = TextRegion(60, 130, 180, 150, "TWO", 20)
        val bubble = finder.find(one)!!
        val upper = bubble.room(one.box, 1f, listOf(two.box))
        val lower = bubble.room(two.box, 1f, listOf(one.box))
        upper.touches(lower) shouldBe false
        upper.touches(one.box) shouldBe true
        lower.touches(two.box) shouldBe true
        bubble.room(one.box, 1f).touches(bubble.room(two.box, 1f)) shouldBe true
    }

    @Test
    fun `The outline of a bubble counts more than the distance`() {
        // Two bubbles that touch, each with two lines
        val width = 400
        val page = IntArray(width * 200) { index ->
            val x = index % width
            val y = index / width
            if (x in setOf(20, 200, 380) || y in setOf(20, 180) || x !in 20..380 || y !in 20..180) BLACK else WHITE
        }
        val finder = finder(page, width)
        val lines = listOf(
            TextRegion(110, 60, 196, 80, "ONE", 20, block = 1),
            TextRegion(110, 105, 196, 125, "TWO", 20, block = 2),
            TextRegion(204, 60, 290, 80, "THREE", 20, block = 1),
            TextRegion(204, 105, 290, 125, "FOUR", 20, block = 2),
        ).map { it.copy(bubble = finder.find(it)) }
        val merged = TextRegion.merge(lines, isRightToLeft = false)
        merged.map { it.text }.toSet() shouldBe setOf("ONE TWO", "THREE FOUR")

        // The translation may use the whole bubble, but not the one next to it
        val room = merged.first { it.text == "ONE TWO" }.let { it.bubble!!.room(it.box, 1f) }
        (room.left in 21..26) shouldBe true
        (room.right in 194..200) shouldBe true
        (room.top in 21..26) shouldBe true
        (room.bottom in 174..180) shouldBe true
    }

    @Test
    fun `Text on the page itself has no bubble`() {
        val width = 1000
        val finder = finder(IntArray(width * 1000) { WHITE }, width)
        finder.find(TextRegion(450, 490, 550, 510, "HELLO", 20)) shouldBe null
    }

    @Test
    fun `Bubbles that run into each other keep their own text`() {
        // Measured on a real page: two round bubbles, the second one lower and more to the left
        val width = 1000
        val page = IntArray(width * 500) { index ->
            val x = index % width
            val y = index / width
            val isFirst = (x - 520) * (x - 520) + (y - 150) * (y - 150) < 120 * 120
            val isSecond = (x - 400) * (x - 400) + (y - 290) * (y - 290) < 90 * 90
            if (isFirst || isSecond) WHITE else BLACK
        }
        val finder = finder(page, width)
        val lines = listOf(
            TextRegion(460, 110, 580, 134, "WHEN YOU", 24, block = 1),
            TextRegion(460, 142, 580, 166, "DO THAT", 24, block = 1),
            TextRegion(340, 270, 440, 294, "I CANNOT", 24, block = 2),
            TextRegion(340, 302, 440, 326, "WORK", 24, block = 2),
        ).map { it.copy(bubble = finder.find(it)) }
        val region = TextRegion.merge(lines, isRightToLeft = false).flatMap {
            TextRegion.split(it, isRightToLeft = false)
        }
        region.map { it.text } shouldBe listOf("WHEN YOU DO THAT", "I CANNOT WORK")
    }

    @Test
    fun `Words that were overlooked in a bubble are noticed`() {
        val width = 600
        val word = Box(260, 178, 340, 198)
        val page = IntArray(width * 400) { index ->
            val x = index % width
            val y = index / width
            val isInside = x in 100..500 && y in 80..280
            val isLetter = Box(x, y, x + 1, y + 1) in word || Box(x, y, x + 1, y + 1) in Box(200, 150, 400, 170)
            if (isInside && !isLetter) WHITE else BLACK
        }
        val line = TextRegion(200, 150, 400, 170, "HELLO", 20)
        val bubble = finder(page, width).find(line)!!
        val missing = bubble.missing(line).single()
        (word in missing.grown(1)) shouldBe true
        val both = listOf(line, TextRegion(260, 178, 340, 198, "YOU", 20))
        bubble.missing(TextRegion(200, 150, 400, 198, "HELLO YOU", 20, lines = both)) shouldBe emptyList()
    }

    @Test
    fun `Letters that look like numbers are put right`() {
        TextRegion.clean("ALREAD4. 4OU G0T IT|", hasSpaces = true) shouldBe "ALREADY. YOU GOT IT"
        TextRegion.clean("YEAH, I GOT RANKEDC.", hasSpaces = true) shouldBe "YEAH, I GOT RANKED C."
        TextRegion.clean("RANKS, CLASSES, CLASSE, RANKED", hasSpaces = true) shouldBe "RANKS, CLASSES, CLASSE, RANKED"
        TextRegion.clean("THE 4TH, 100 AND 40", hasSpaces = true) shouldBe "THE 4TH, 100 AND 40"
        TextRegion.clean("MIRAND0, AGENT007", hasSpaces = true) shouldBe "MIRANDO, AGENT007"
        TextRegion.lowerCapitals("WHERE IS KUROSE-SAN?") shouldBe "Where is Kurose-san?"
    }

    @Test
    fun `Spanish sentences keep their first mark`() {
        TextRegion.openMarks("iLO SABÍA! żQUÉ HACES?") shouldBe "¡LO SABÍA! ¿QUÉ HACES?"
        TextRegion.openMarks("ižE-EH?!") shouldBe "¡¿E-EH?!"
        TextRegion.openMarks("éVERDAD? Es él") shouldBe "¿VERDAD? Es él"
        TextRegion.openMarks("Sí, y la isla") shouldBe "Sí, y la isla"
    }

    @Test
    fun `Three dots are not a colon`() {
        TextRegion.clean("없어요:", hasSpaces = true) shouldBe "없어요..."
        TextRegion.clean("E-EH.:", hasSpaces = true) shouldBe "E-EH..."
        TextRegion.clean("THIS IS THE PLAN:", hasSpaces = true) shouldBe "THIS IS THE PLAN:"
        TextRegion.clean("AT 10:30..", hasSpaces = true) shouldBe "AT 10:30.."
    }

    @Test
    fun `Letters that are read twice count once`() {
        val sentence = TextRegion(100, 100, 300, 200, "ASÍ QUE ES EN MI CASA", 20)
        val part = TextRegion(110, 90, 180, 125, "ASÍ QUE", 20)
        part.isRepeatedBy(sentence) shouldBe true
        sentence.isRepeatedBy(part) shouldBe false
        TextRegion(110, 60, 180, 105, "HOLA", 20).isRepeatedBy(sentence) shouldBe false

        // Just as long, so only one of them goes
        val again = TextRegion(112, 92, 182, 127, "ASI QUE", 20)
        again.isRepeatedBy(part) shouldBe true
        part.isRepeatedBy(again) shouldBe false
    }

    @Test
    fun `The website of the translators is left alone`() {
        TextRegion.isAddress("A fb.com/some.page") shouldBe true
        TextRegion.isAddress("@some.online") shouldBe true
        TextRegion.isAddress("Wait...Come here") shouldBe false
        TextRegion.isAddress("LOOK AT SOME.COM, IT IS GREAT") shouldBe false
    }

    private fun finder(page: IntArray, width: Int) = BubbleFinder(width, page.size / width) { box ->
        IntArray(box.width * box.height) { page[(box.top + it / box.width) * width + box.left + it % box.width] }
    }

    private companion object {
        const val WHITE = -1
        const val BLACK = 0xFF000000.toInt()
    }
}
