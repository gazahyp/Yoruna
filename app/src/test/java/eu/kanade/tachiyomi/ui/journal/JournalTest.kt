package eu.kanade.tachiyomi.ui.journal

import eu.kanade.tachiyomi.data.backup.create.creators.PicturesBackupCreator.Companion.upTo
import eu.kanade.tachiyomi.data.backup.models.BackupPicture
import eu.kanade.tachiyomi.ui.bookmark.PageBookmark
import eu.kanade.tachiyomi.ui.journal.PanelGallery.Companion.plusInOrder
import eu.kanade.tachiyomi.ui.journal.ReadingJournal.Companion.added
import eu.kanade.tachiyomi.ui.journal.ReadingJournal.Companion.includes
import eu.kanade.tachiyomi.ui.journal.ReadingJournal.Companion.merged
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import tachiyomi.domain.chapter.model.Chapter
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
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
    fun `Phones are summed up, but the history that all of them know counts once`() {
        val here = mapOf(1 to listOf(one.copy(time = 5)), 2 to listOf(one))
        val there = mapOf(
            1 to listOf(one.copy(millis = 4000, chapters = 2, time = 9)),
            2 to listOf(one),
            3 to listOf(two),
        )
        val total = ReadingJournal.total(listOf(here, there, emptyMap()))
        total.mapValues { (_, read) -> read.map { it.millis to it.chapters } } shouldBe
            mapOf(1 to listOf(5000L to 3), 2 to listOf(1000L to 1), 3 to listOf(5000L to 1))
    }

    @Test
    fun `Of two copies of the same journal the newer one counts`() {
        val old = mapOf(1 to listOf(one.copy(time = 5), two))
        val new = mapOf(1 to listOf(one.copy(millis = 3000, time = 8)), 2 to listOf(two))
        val both = mapOf(1 to listOf(one.copy(millis = 3000, time = 8), two), 2 to listOf(two))
        ReadingJournal.newest(old, new) shouldBe both
        ReadingJournal.newest(new, old).mapValues { it.value.toSet() } shouldBe both.mapValues { it.value.toSet() }
    }

    @Test
    fun `What was removed stays away until it is read again`() {
        val zone = ZoneId.of("UTC")
        val day = LocalDate.of(2026, 12, 30)
        val noon = day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val removed = emptyMap<String, Long>().merged(mapOf(one.key to noon, two.key to 5), noon + 1)
        removed shouldBe mapOf(one.key to noon)
        removed.includes(one.copy(time = noon - 1), day, zone) shouldBe true
        removed.includes(one.copy(time = noon + 1), day, zone) shouldBe false
        // What comes from the history only has its day
        removed.includes(one, day, zone) shouldBe true
        removed.includes(one, day.plusDays(1), zone) shouldBe false
        removed.includes(two, day, zone) shouldBe false
        mapOf(ReadingJournal.EVERYTHING to noon).includes(two, day, zone) shouldBe true
    }

    @Test
    fun `Pictures that do not fit in a backup are left out`(@TempDir folder: File) {
        val pictures = listOf(30, 100, 20, 0).mapIndexed { index, size ->
            BackupPicture.Stored(File(folder, "$index").apply { writeBytes(ByteArray(size)) }, 1, "$index")
        }
        pictures.upTo(60).map { it.info }.toList() shouldContainExactly listOf("0", "2")
        pictures.upTo(Long.MAX_VALUE).map { it.info }.toList() shouldContainExactly listOf("0", "1", "2")
    }

    @Test
    fun `A picture that comes back takes its place in the gallery`() {
        val place = PageBookmark(source = 1, mangaUrl = "/a", chapterUrl = "/a/1", page = 0)
        val items = listOf("300_1", "100_1").map { GalleryItem(it, place) }
        items.plusInOrder(GalleryItem("200_1", place)).map { it.id } shouldContainExactly
            listOf("300_1", "200_1", "100_1")
        items.plusInOrder(items[1]) shouldBe items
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

    @Test
    fun `Every chapter knows its place, also with two groups or without numbers`() {
        val chapter = Chapter.create().copy(id = 1, chapterNumber = 1.0, sourceOrder = 3)
        val chapters = listOf(
            chapter.copy(id = 4, chapterNumber = 2.0, sourceOrder = 0),
            chapter.copy(id = 3, chapterNumber = 1.5, sourceOrder = 1),
            chapter.copy(id = 2, sourceOrder = 2),
            chapter,
        )
        ComicProgress.positions(chapters) shouldBe mapOf(1L to 1, 2L to 1, 3L to 2, 4L to 3)
        val extra = chapter.copy(id = 5, chapterNumber = -1.0, sourceOrder = -1)
        ComicProgress.positions(chapters + extra)[5L] shouldBe 4
        ComicProgress.positions(emptyList()) shouldBe emptyMap()
    }

    @Test
    fun `The dice goes by what is read most, without secrets`() {
        val weights = ComicDice.weights(listOf(one, two, one, two)) { it == two.key }
        weights.map { it.first.title } shouldContainExactly listOf("A")
        ComicDice.weights(listOf(one, two)).map { it.first.title } shouldContainExactly listOf("B", "A")
        ComicDice.weights(emptyList()) shouldBe emptyList()

        val shares = ComicDice.genreShares(
            listOf(listOf("Action", "Drama") to 30L, listOf("action ") to 10L, null to 5L),
        )
        shares shouldBe mapOf("action" to 1.0, "drama" to 0.75)
        ComicDice.fit(listOf("ACTION"), shares) shouldBe 3.0
        ComicDice.fit(null, shares) shouldBe 1.0
    }

    @Test
    fun `The dice leaves a chance to all, and more to the favourites`() {
        val random = Random(1)
        val rolls = List(1000) {
            ComicDice.choose(listOf("a", "b", "never"), random) {
                mapOf("a" to 3.0, "b" to 1.0)[it]
                    ?: 0.0
            }
        }
        rolls.toSet() shouldBe setOf("a", "b")
        (rolls.count { it == "a" } in 650..850) shouldBe true
        ComicDice.choose(emptyList<String>(), random) { 1.0 } shouldBe null
        ComicDice.inTurns(listOf(listOf(1, 2, 3), emptyList(), listOf(4))) shouldContainExactly listOf(1, 4, 2, 3)
    }
}
