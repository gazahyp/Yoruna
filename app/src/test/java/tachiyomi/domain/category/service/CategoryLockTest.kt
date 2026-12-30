package tachiyomi.domain.category.service

import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.category.model.CategoryManga
import tachiyomi.domain.category.repository.CategoryRepository
import tachiyomi.domain.library.service.LibraryPreferences

class CategoryLockTest {

    private val lockedIds = MutableStateFlow(setOf("3"))

    private val repository = mockk<CategoryRepository> {
        every { getMangaByCategoryIdsAsFlow(setOf(3L)) } returns
            MutableStateFlow(listOf(CategoryManga(mangaId = 1, source = 7, url = "/one")))
    }

    private val lockedCategories = mockk<Preference<Set<String>>> {
        every { changes() } returns lockedIds
        every { get() } answers { lockedIds.value }
    }

    private val preferences = mockk<LibraryPreferences> {
        every { lockedCategories } returns this@CategoryLockTest.lockedCategories
    }

    @Test
    fun `Hides the comics of a locked category until the lock is opened`() = runTest {
        val lock = CategoryLock(repository, preferences, backgroundScope)

        lock.visible(listOf(1L, 2L)) { it } shouldBe listOf(2L)
        lock.closedCategories.first() shouldBe setOf(3L)
        lock.hidden.first().contains(source = 7, url = "/one") shouldBe true

        lock.open()
        lock.visible(listOf(1L, 2L)) { it } shouldBe listOf(1L, 2L)
        lock.closedCategories.first() shouldBe emptySet()
        // Widgets stay on the screen of the phone
        lock.locked.first().ids shouldBe setOf(1L)

        lock.close()
        lock.visible(listOf(1L, 2L)) { it } shouldBe listOf(2L)
    }

    @Test
    fun `Counts every comic as locked until the locked ones are known`() = runTest {
        val lock = CategoryLock(repository, preferences, backgroundScope)

        lock.isLocked(2) shouldBe true
        runCurrent()
        lock.isLocked(2) shouldBe false
        lock.isLocked(1) shouldBe true
        lock.open()
        lock.isLocked(1) shouldBe true
        lock.isHidden(1) shouldBe false
    }

    @Test
    fun `Hides nothing without a locked category`() = runTest {
        lockedIds.value = emptySet()
        val lock = CategoryLock(repository, preferences, backgroundScope)

        lock.isLocked(1) shouldBe false
        lock.visible(listOf(1L, 2L)) { it } shouldBe listOf(1L, 2L)
    }
}
