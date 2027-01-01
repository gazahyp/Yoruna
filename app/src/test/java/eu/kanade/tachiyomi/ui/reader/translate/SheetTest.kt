package eu.kanade.tachiyomi.ui.reader.translate

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class SheetTest {

    @Test
    fun `No picture covers another one`() {
        val sizes = List(30) { (100 + it * 37 % 700) to (60 + it * 53 % 500) } + (2400 to 300) + (300 to 2400)
        val places = Sheet.pack(sizes)
        places.size shouldBe sizes.size
        places.indices.forEach { a ->
            (a + 1 until places.size).filter { places[it].sheet == places[a].sheet }.forEach { b ->
                val apart = places[a].left + sizes[a].first + Sheet.GAP <= places[b].left ||
                    places[b].left + sizes[b].first + Sheet.GAP <= places[a].left ||
                    places[a].top + sizes[a].second + Sheet.GAP <= places[b].top ||
                    places[b].top + sizes[b].second + Sheet.GAP <= places[a].top
                apart shouldBe true
            }
        }
        Sheet.pack(emptyList()) shouldBe emptyList()
        Sheet.pack(listOf(5000 to 5000)) shouldBe listOf(Sheet.Place(0, 0, 0))
    }

    @Test
    fun `Questions are answered together, also when some have none or several`() = runTest {
        val rounds = mutableListOf<Int>()
        val together = Together<Int, Int>(4) { all ->
            rounds += all.size
            all.map { it * 10 }
        }
        val answers = List(4) { worker ->
            async { List(worker) { together.ask(worker) }.sum().also { together.leave() } }
        }.awaitAll()
        answers shouldBe listOf(0, 10, 40, 90)
        rounds shouldBe listOf(3, 2, 1)
    }

    @Test
    fun `Nobody waits forever when an answer fails`() = runTest {
        assertThrows<IllegalStateException> {
            kotlinx.coroutines.coroutineScope {
                val together = Together<Int, Int>(2) { error("No") }
                List(2) { async { together.ask(it) } }.awaitAll()
            }
        }
    }
}
