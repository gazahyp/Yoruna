package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupRemovedTitle
import eu.kanade.tachiyomi.data.backup.sync.RemovedTitles
import eu.kanade.tachiyomi.data.backup.sync.SyncedLibrary
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.manga.model.Manga
import kotlin.time.Instant

class SyncedLibraryTest {

    private fun manga(url: String) = Manga.create().copy(
        source = 1,
        url = url,
        favoriteAt = Instant.fromEpochMilliseconds(1),
    )

    private fun title(url: String, removedAt: Long = 0) = BackupRemovedTitle(1, url, removedAt)

    @Test
    fun `a title that is gone since the last sync was removed`() {
        val library = SyncedLibrary(titles = listOf(title("a"), title("b")))

        library.removedUntil(100, listOf(manga("a"))).toList() shouldContainExactly listOf(title("b", 100))
    }

    @Test
    fun `an empty library next to a big one removes nothing`() {
        val library = SyncedLibrary(titles = (1..20).map { title("$it") })

        library.removedUntil(100, emptyList()).toList().shouldBeEmpty()
    }

    @Test
    fun `the last titles of a small library can all be removed`() {
        val library = SyncedLibrary(titles = listOf(title("a"), title("b")))

        library.removedUntil(100, emptyList()).toList() shouldContainExactly listOf(title("a", 100), title("b", 100))
    }

    @Test
    fun `a title that was added again after the removal stays`() {
        val removed = RemovedTitles(listOf(title("a", 100)))

        removed.includes(BackupManga(source = 1, url = "a", dateAdded = 50, favorite = true)) shouldBe true
        removed.includes(BackupManga(source = 1, url = "a", dateAdded = 150, favorite = true)) shouldBe false
        removed.includes(BackupManga(source = 2, url = "a", dateAdded = 50, favorite = true)) shouldBe false
    }

    @Test
    fun `the last removal counts and old ones are forgotten`() {
        val year = 365L * 24 * 60 * 60 * 1000
        val removed =
            RemovedTitles(listOf(title("a", 10), title("back", year))) + listOf(title("a", year), title("old", 5))

        removed.cleaned(year + 10, listOf(manga("back"))).toList() shouldContainExactly listOf(title("a", year))
    }
}
