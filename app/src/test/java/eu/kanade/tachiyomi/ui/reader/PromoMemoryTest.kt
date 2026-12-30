package eu.kanade.tachiyomi.ui.reader

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import org.junit.jupiter.api.Test

class PromoMemoryTest {

    /** A chapter whose pages are all different from those of other chapters, except for [same]. */
    private fun PromoMemory.read(
        chapter: String,
        pages: Int = 20,
        same: Map<Int, String> = emptyMap(),
        comic: Long = 1,
        source: Long = 1,
        looksAt: List<Int> = PromoMemory.places(pages),
        name: String = chapter,
    ) = looksAt.fold(this) { memory, index ->
        memory.add(comic, name, source, pages, index, same[index] ?: "$chapter-$index")
    }

    @Test
    fun `looks at both ends and the middle`() {
        PromoMemory.places(20) shouldContainExactlyInAnyOrder listOf(0, 1, 2, 3, 4, 9, 10, 11, 15, 16, 17, 18, 19)
        PromoMemory.places(6) shouldContainExactlyInAnyOrder listOf(0, 1, 2, 3, 4, 5)
        PromoMemory.places(5) shouldContainExactlyInAnyOrder listOf(0, 1, 2, 3, 4)
        PromoMemory.places(2) shouldContainExactly listOf(0, 1)
        PromoMemory.places(0).shouldBeEmpty()
    }

    @Test
    fun `hides the picture that comes back at the end`() {
        val memory = PromoMemory()
            .read("1", pages = 20, same = mapOf(19 to "ad"))
            .read("2", pages = 31, same = mapOf(29 to "ad"))
        memory.promos shouldContainExactly setOf("ad")
    }

    @Test
    fun `knows it before the last pages are there`() {
        val first = PromoMemory().read("1", same = mapOf(0 to "ad"))
        first.promos.shouldBeEmpty()
        first.read("2", same = mapOf(0 to "ad"), looksAt = listOf(0, 1, 9, 10)).promos.shouldBeEmpty()
        first.read("2", same = mapOf(0 to "ad"), looksAt = listOf(0, 1, 9, 10, 11)).promos shouldBe setOf("ad")
    }

    @Test
    fun `keeps a picture that is at the other end`() {
        // The last page of a chapter, shown again when the next one starts
        val memory = PromoMemory()
            .read("1", same = mapOf(19 to "cliffhanger"))
            .read("2", same = mapOf(0 to "cliffhanger"))
        memory.promos.shouldBeEmpty()
    }

    @Test
    fun `keeps the pages of a chapter that is there twice`() {
        val pages = (0 until 20).associateWith { "page-$it" }
        val twice = PromoMemory()
            .read("1", same = pages)
            .read("1 again", same = pages)
        twice.promos.shouldBeEmpty()

        // With a page more at the start
        val shifted = PromoMemory()
            .read("1", same = pages)
            .read("1 again", pages = 21, same = pages.mapKeys { it.key + 1 } + (0 to "new"))
        shifted.promos.shouldBeEmpty()
    }

    @Test
    fun `compares only different chapters`() {
        // The same chapter in two sources
        val memory = PromoMemory()
            .read("1", same = mapOf(19 to "end"), source = 1, name = "1.0")
            .read("one", same = mapOf(19 to "end"), source = 2, name = "1.0")
        memory.promos.shouldBeEmpty()
        memory.comics.getValue(1).map { it.source } shouldContainExactly listOf(2L)
    }

    @Test
    fun `compares only chapters of the same comic`() {
        val memory = PromoMemory()
            .read("1", same = mapOf(19 to "end"), comic = 1)
            .read("2", same = mapOf(19 to "end"), comic = 2)
        memory.promos.shouldBeEmpty()
    }

    @Test
    fun `keeps everything when too much is the same`() {
        val same = PromoMemory.ends(20).associateWith { "same-$it" }
        PromoMemory().read("1", same = same).read("2", same = same).promos.shouldBeEmpty()
    }

    @Test
    fun `learns nothing from short chapters`() {
        val memory = PromoMemory()
        memory.read("1", pages = 4) shouldBeSameInstanceAs memory
    }

    @Test
    fun `learns nothing from the same page twice`() {
        val memory = PromoMemory().read("1")
        memory.read("1") shouldBeSameInstanceAs memory
    }

    @Test
    fun `never hides what the user wants to see`() {
        val hidden = PromoMemory()
            .read("1", same = mapOf(19 to "end"))
            .read("2", same = mapOf(19 to "end"))
        hidden.promos shouldBe setOf("end")

        val shown = hidden.keep(setOf("end"))
        shown.promos.shouldBeEmpty()
        shown.read("3", same = mapOf(19 to "end")).promos.shouldBeEmpty()
        shown.hide("end").promos shouldBe setOf("end")
        shown.hide("end").kept.shouldBeEmpty()
    }

    @Test
    fun `forgets old chapters and comics but not the pictures`() {
        var memory = PromoMemory()
        repeat(10) { memory = memory.read("$it", same = mapOf(19 to "ad")) }
        memory.comics.getValue(1).map { it.key } shouldContainExactly listOf("5", "6", "7", "8", "9")

        repeat(50) { memory = memory.read("1", comic = 100L + it) }
        memory.comics.size shouldBe 40
        memory.comics.keys.last() shouldBe 149
        memory.promos shouldBe setOf("ad")
    }
}
