package eu.kanade.tachiyomi.ui.reader.setting

import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences.OneHandedMode
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class GenreModesTest {

    private val strip = ReadingMode.WEBTOON.flagValue
    private val stripWithGaps = ReadingMode.CONTINUOUS_VERTICAL.flagValue
    private val pages = ReadingMode.RIGHT_TO_LEFT.flagValue

    private fun find(vararg genres: String, source: String? = null, modes: Map<String, Int> = GenreModes.DEFAULT) =
        GenreModes.find(modes, genres.toList(), source)

    @Test
    fun `finds a genre however it is written`() {
        find("Action", "Long Strip") shouldBe "Long Strip"
        find("long-strips") shouldBe "Long Strip"
        find("WEBTOONS") shouldBe "Webtoon"
        find("Action", "Romance") shouldBe null
        GenreModes.find(GenreModes.DEFAULT, null, null) shouldBe null
    }

    @Test
    fun `manga as a genre says the least`() {
        find("Manga", "Action", "Manhwa") shouldBe "Manhwa"
        find("Manga", "Action") shouldBe "Manga"
    }

    @Test
    fun `the name of the source decides when the genres do not tell the kind`() {
        find("Action", source = "Webtoons.com") shouldBe "Webtoon"
        find("Action", source = "Manhwa Indo") shouldBe "Manhwa"
        find(source = "Manga Something") shouldBe null
        find("Manga", source = "Manhwa Indo") shouldBe "Manga"
        find("Comic", source = "Manhwa Indo") shouldBe null
    }

    @Test
    fun `opens strips as a strip and the rest as usual`() {
        GenreModes.modeFor(GenreModes.DEFAULT, "Manhwa", pages) shouldBe strip
        GenreModes.modeFor(GenreModes.DEFAULT, "Manga", pages) shouldBe pages
        GenreModes.modeFor(GenreModes.DEFAULT, null, pages) shouldBe pages
    }

    @Test
    fun `keeps a default mode that scrolls down already`() {
        GenreModes.modeFor(GenreModes.DEFAULT, "Manhwa", stripWithGaps) shouldBe stripWithGaps
        // Chosen by the user
        val modes = GenreModes.DEFAULT - "Manhua"
        GenreModes.modeFor(modes, "Manhwa", stripWithGaps) shouldBe strip
    }

    @Test
    fun `a new genre comes first and only once`() {
        val modes = GenreModes.add(GenreModes.DEFAULT, " Horror ")
        modes.keys.toList() shouldContainExactly listOf("Horror") + GenreModes.DEFAULT.keys
        modes["Horror"] shouldBe ReadingMode.DEFAULT.flagValue
        GenreModes.add(modes, "horrors") shouldBe modes
        GenreModes.add(modes, " - ") shouldBe modes
        find("Horror", modes = modes) shouldBe "Horror"
    }

    @Test
    fun `one hand has only its own tap zones and none at all`() {
        ReaderPreferences.tapZones(2, OneHandedMode.OFF).keys shouldContainExactly (0..5).toSet()
        // Remembers the choice for later
        ReaderPreferences.tapZones(2, OneHandedMode.LEFT).keys shouldContainExactly setOf(2, 5)
        ReaderPreferences.tapZones(5, OneHandedMode.RIGHT).keys shouldContainExactly setOf(0, 5)
    }
}
