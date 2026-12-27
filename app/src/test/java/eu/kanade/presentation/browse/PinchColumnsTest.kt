package eu.kanade.presentation.browse

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.presentation.core.components.pinchColumns

class PinchColumnsTest {

    @Test
    fun `spreading the fingers gives fewer and bigger covers`() {
        pinchColumns(columns = 4, zoom = 1.3f, range = 1..10).first shouldBe 3
        pinchColumns(columns = 4, zoom = 1.6f, range = 1..10).first shouldBe 2
    }

    @Test
    fun `closing the fingers gives more and smaller covers`() {
        pinchColumns(columns = 2, zoom = 0.79f, range = 1..10).first shouldBe 3
    }

    @Test
    fun `a small pinch changes nothing and is kept`() {
        pinchColumns(columns = 3, zoom = 1.1f, range = 1..10) shouldBe (3 to 1.1f)
    }

    @Test
    fun `the count stays in the range`() {
        pinchColumns(columns = 1, zoom = 5f, range = 1..10).first shouldBe 1
        pinchColumns(columns = 10, zoom = 0.1f, range = 1..10).first shouldBe 10
    }
}
