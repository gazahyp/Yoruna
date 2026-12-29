package eu.kanade.tachiyomi.ui.journal

import eu.kanade.tachiyomi.ui.journal.ReadingJournal.Companion.added
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter
import kotlin.random.Random

class JournalTest {

    private val one = JournalEntry(source = 1, url = "/a", title = "A", millis = 1000, chapters = 1)
    private val two = one.copy(url = "/b", title = "B", millis = 5000)

    @Test
    fun `The same comic on the same day is one entry`() {
        val month = emptyMap<Int, List<JournalEntry>>().added(3, one).added(3, two).added(3, one).added(4, one)
        month.getValue(3) shouldContainExactly listOf(one.copy(millis = 2000, chapters = 2), two)
        month.getValue(4) shouldContainExactly listOf(one)
    }

    @Test
    fun `The recap sums up, finds the longest run, and leaves secrets out`() {
        val days = listOf(listOf(one), listOf(one, two), emptyList(), listOf(two))
        val recap = ReadingRecap.of(days)
        recap.millis shouldBe 12_000
        recap.chapters shouldBe 4
        recap.days shouldBe 3
        recap.longestRun shouldBe 2
        recap.comics.map { it.title } shouldContainExactly listOf("B", "A")

        val open = ReadingRecap.of(days) { it == two.key }
        open.comics.map { it.title } shouldContainExactly listOf("A")
        open.days shouldBe 2
        ReadingRecap.of(listOf(emptyList())).isEmpty shouldBe true
    }

    @Test
    fun `The pace ignores what was only opened or left open`() {
        val minute = 60_000L
        ReadingPace.average(listOf(500, 3 * minute, 4 * minute, 5 * minute, 900 * minute)) shouldBe 4 * minute
        ReadingPace.average(listOf(500, 3 * minute)) shouldBe null
        ReadingPace.toMinutes(10) shouldBe 1
        ReadingPace.toMinutes(150_000) shouldBe 3
    }

    @Test
    fun `A comic has one status, also when its url has a separator`() {
        val key = "1|/a|b"
        val texts = ReadingStatuses.changed(setOf("Paused|2|/c"), key, ReadingStatus.Reading)
        val changed = ReadingStatuses.changed(texts, key, ReadingStatus.Dropped)
        ReadingStatuses.parse(changed) shouldBe
            mapOf("2|/c" to ReadingStatus.Paused, key to ReadingStatus.Dropped)
        ReadingStatuses.changed(changed, key, null) shouldBe setOf("Paused|2|/c")
        ReadingStatuses.parse(setOf("Unknown|1|/a")) shouldBe emptyMap()
    }

    @Test
    fun `Every comic is on the shelf that fits`() {
        val day = 24 * 60 * 60_000L
        val now = 1000 * day
        fun shelf(read: Long, total: Long, ago: Long = 1, status: ReadingStatus? = null) =
            AutoShelf.of(read, total, now - ago * day, status, now)
        shelf(read = 48, total = 50) shouldBe AutoShelf.AlmostDone
        shelf(read = 48, total = 50, ago = 40) shouldBe AutoShelf.LeftBehind
        shelf(read = 2, total = 50) shouldBe AutoShelf.JustStarted
        shelf(read = 25, total = 50) shouldBe null
        shelf(read = 50, total = 50) shouldBe null
        shelf(read = 48, total = 50, status = ReadingStatus.Paused) shouldBe null
        AutoShelf.of(read = 0, total = 50, lastRead = 0, status = null, now = now) shouldBe null
    }

    @Test
    fun `Picks fit the mood and the time`() {
        val minute = 60_000L
        val candidates = listOf(
            ReadingPicker.Candidate(
                "Funny",
                listOf("Comedy"),
                unread = 20,
                hasStarted = true,
                chapterMillis =
                5 * minute,
            ),
            ReadingPicker.Candidate(
                "Long",
                listOf("Comedy"),
                unread = 9,
                hasStarted = true,
                chapterMillis = 40 * minute,
            ),
            ReadingPicker.Candidate(
                "Sad",
                listOf("Tragedy"),
                unread = 3,
                hasStarted = false,
                chapterMillis = 5 * minute,
            ),
            ReadingPicker.Candidate("Read", listOf("Comedy"), unread = 0, hasStarted = true, chapterMillis = minute),
        )
        ReadingPicker.pick(candidates, Mood.Funny, 10, Random(1)) shouldContainExactly
            listOf(ReadingPicker.Pick("Funny", chapters = 2, minutes = 10))
        ReadingPicker.pick(candidates, Mood.Any, null, Random(1)).map { it.item }.toSet() shouldBe
            setOf("Funny", "Long", "Sad")
    }

    @Test
    fun `A trip takes chapters in turns until the time is full`() {
        val comics = listOf(
            TripPlan.Comic(mangaId = 1, chapterMillis = 10, ready = 2, missing = listOf(11, 12, 13)),
            TripPlan.Comic(mangaId = 2, chapterMillis = 20, ready = 0, missing = listOf(21)),
        )
        val plan = TripPlan.of(comics, 60)
        plan shouldBe mapOf(1L to listOf(11L, 12L), 2L to listOf(21L))
        TripPlan.millis(comics, plan) shouldBe 60
        TripPlan.of(comics, 20) shouldBe mapOf(1L to emptyList(), 2L to emptyList())
    }

    @Test
    fun `The same chapter of two groups counts once`() {
        val chapter = Chapter.create().copy(id = 1, chapterNumber = 1.0, read = true)
        val chapters = listOf(
            chapter,
            chapter.copy(id = 2, read = false),
            chapter.copy(id = 3, chapterNumber = 2.0, read = false),
            chapter.copy(id = 4, chapterNumber = -1.0, read = false),
        )
        ComicProgress.of(chapters) shouldBe ComicProgress(total = 3, left = 2, isStarted = true)
        ComicProgress.of(emptyList()).fraction shouldBe 0f
    }

    @Test
    fun `Only pages that are too large get smaller`() {
        PanelGallery.sampleFor(1000, 1500) shouldBe 1
        PanelGallery.sampleFor(1000, 30_000) shouldBe 2
        PanelGallery.sampleFor(-1, -1) shouldBe 1
    }
}
