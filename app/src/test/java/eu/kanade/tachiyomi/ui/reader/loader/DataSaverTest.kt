package eu.kanade.tachiyomi.ui.reader.loader

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class DataSaverTest {

    @Test
    fun `The original address goes to the service as a whole`() {
        val url = DataSaver.smallImageUrl("https://img.example/a b/1.jpg?token=x&y=1")!!
        url.host shouldBe "wsrv.nl"
        url.queryParameter("url") shouldBe "https://img.example/a b/1.jpg?token=x&y=1"
        url.queryParameter("w") shouldBe "1080"
    }

    @Test
    fun `Pages that only the source can handle stay as they are`() {
        DataSaver.smallImageUrl("https://img.example/1.jpg#scrambled_4").shouldBeNull()
        DataSaver.smallImageUrl("https://img.example/1.GIF").shouldBeNull()
        DataSaver.smallImageUrl("data:image/png;base64,AA").shouldBeNull()
        DataSaver.smallImageUrl("").shouldBeNull()
    }

    @Test
    fun `MangaDex pages use its own small copies`() {
        val answer = "https://api.mangadex.org/at-home/server/ee65f05d-c377"
        DataSaver.mangaDexAnswer("https://server.example,$answer,1700000000") shouldBe answer
        DataSaver.mangaDexAnswer("https://other.example/1").shouldBeNull()

        val chapter = DataSaver.MangaDexAnswer.Chapter(
            "abc",
            listOf("1-x.png", "2-y.png"),
            listOf("1-s.jpg", "2-t.jpg"),
        )
        chapter.smallCopyOf("/data/abc/2-y.png") shouldBe "/data-saver/abc/2-t.jpg"
        chapter.smallCopyOf("https://server.example/data/abc/1-x.png") shouldBe
            "https://server.example/data-saver/abc/1-s.jpg"
        chapter.smallCopyOf("/data/abc/3-z.png").shouldBeNull()
    }
}
