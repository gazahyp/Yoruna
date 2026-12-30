package eu.kanade.tachiyomi.ui.stats

import eu.kanade.presentation.more.stats.data.StatsData.Habits.Genre
import io.kotest.matchers.shouldBe
import kotlinx.datetime.TimeZone
import org.junit.jupiter.api.Test
import tachiyomi.domain.history.model.ReadTime
import tachiyomi.domain.manga.model.Manga
import kotlin.time.Instant

class ReadingHabitsTest {

    private fun time(mangaId: Long, duration: Long, at: String = "2026-12-30T13:20:00Z") =
        ReadTime(mangaId, Instant.parse(at), duration)

    private fun manga(id: Long, vararg genres: String) = Manga.create().copy(id = id, genre = genres.asList())

    @Test
    fun `Puts the genre with the longest reading time first`() {
        val times = listOf(time(1, 10), time(1, 5), time(2, 20), time(9, 100))
        val library = listOf(
            manga(1, "Action", "Comedy"),
            manga(2, "comedy ", "Drama", "Drama"),
            manga(3, "Horror"),
        )

        ReadingHabits.favoriteGenres(times, library) shouldBe listOf(
            Genre("Comedy", 35),
            Genre("Drama", 20),
            Genre("Action", 15),
        )
    }

    @Test
    fun `Leaves out what is not a genre`() {
        ReadingHabits.favoriteGenres(listOf(time(1, 10)), listOf(manga(1, "Content rating: Safe", " "))) shouldBe
            emptyList()
    }

    @Test
    fun `Counts the reading time by the clock of the phone`() {
        val times = listOf(
            time(1, 10, "2026-12-30T13:20:00Z"),
            time(2, 5, "2026-12-29T13:59:00Z"),
            time(2, 7, "2026-12-30T17:00:00Z"),
        )

        val durations = ReadingHabits.durationPerHour(times, TimeZone.of("Asia/Jakarta"))

        durations.size shouldBe 24
        durations[20] shouldBe 15
        durations[0] shouldBe 7
        durations.sum() shouldBe 22
        ReadingHabits.durationPerHour(emptyList(), TimeZone.UTC) shouldBe emptyList()
    }
}
