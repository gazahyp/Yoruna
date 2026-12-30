package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.models.BackupMark
import eu.kanade.tachiyomi.data.backup.sync.SyncedMarks
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import org.junit.jupiter.api.Test

class SyncedMarksTest {

    private val one = "status" to "1|/one"
    private val two = "status" to "1|/two"

    private fun SyncedMarks.texts() = toList().map { "${it.key} ${it.value} ${it.time}" }

    @Test
    fun `The newest choice of any phone counts`() {
        val here = SyncedMarks(emptyList()).changedUntil(100, mapOf(one to "Reading", two to "Paused"))
        val there = SyncedMarks(emptyList()).changedUntil(200, mapOf(one to "Finished"))
        val both = listOf("1|/one Finished 200", "1|/two Paused 100")
        (here + there.toList()).texts() shouldContainExactlyInAnyOrder both
        (there + here.toList()).texts() shouldContainExactlyInAnyOrder both
    }

    @Test
    fun `What did not change keeps its time`() {
        val first = SyncedMarks(emptyList()).changedUntil(100, mapOf(one to "Reading"))
        first.changedUntil(300, mapOf(one to "Reading", two to "Paused")).texts() shouldContainExactlyInAnyOrder
            listOf("1|/one Reading 100", "1|/two Paused 300")
    }

    @Test
    fun `A choice that was taken back stays away on every phone`() {
        val first = SyncedMarks(emptyList()).changedUntil(100, mapOf(one to "Reading", two to "Paused"))
        val taken = first.changedUntil(200, mapOf(two to "Paused"))
        (taken + first.toList()).texts() shouldContainExactlyInAnyOrder listOf("1|/one  200", "1|/two Paused 100")
        // A year is enough for every phone to hear of it
        taken.cleaned(200 + 366L * 24 * 60 * 60 * 1000).texts() shouldContainExactlyInAnyOrder
            listOf("1|/two Paused 100")
    }

    @Test
    fun `Losing everything at once is not a choice`() {
        val many = (1..10).associate { ("status" to "1|/$it") to "Reading" }
        val known = SyncedMarks(emptyList()).changedUntil(100, many)
        known.changedUntil(200, emptyMap()).texts() shouldContainExactlyInAnyOrder known.texts()
        SyncedMarks(emptyList()).changedUntil(100, mapOf(one to "Reading")).changedUntil(200, emptyMap()).texts()
            .shouldContainExactlyInAnyOrder("1|/one  200")
    }

    @Test
    fun `Two phones that chose at the same time come to the same end`() {
        val here = listOf(BackupMark("status", "1|/one", "Paused", 100))
        val there = listOf(BackupMark("status", "1|/one", "Reading", 100))
        (SyncedMarks(here) + there).texts() shouldContainExactlyInAnyOrder (SyncedMarks(there) + here).texts()
        SyncedMarks(emptyList()).toList().shouldBeEmpty()
    }
}
