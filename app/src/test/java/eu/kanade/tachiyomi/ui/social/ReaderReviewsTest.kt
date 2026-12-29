package eu.kanade.tachiyomi.ui.social

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ReaderReviewsTest {

    @Test
    fun `Codes of the website are gone and spoilers stay hidden`() {
        ReviewText.plain("**Great** &amp; [b]fun[/b] [as of chapter 12]") shouldBe "Great & fun [as of chapter 12]"
        ReviewText.plain("So [spoiler]he dies[/spoiler] and ||she too||") shouldBe
            "So ${ReviewText.HIDDEN} and ${ReviewText.HIDDEN}"
        ReviewText.plain("[url=https://a.example]here[/url] or [there](https://b.example/x)") shouldBe "here or there"
        ReviewText.plain("> old words\r\n\r\n\r\n\r\nMy answer<br>ends") shouldBe "old words\n\nMy answer\nends"
        ReviewText.plain("[quote=Someone]old[/quote]New") shouldBe "New"
        ReviewText.plain("2 * 3 * 4") shouldBe "2 * 3 * 4"
    }

    @Test
    fun `The comic wins over the novel and the title that only looks alike`() {
        val answer = ReaderReviews.json.decodeFromString<ReaderReviews.SearchAnswer>(
            """{"total_hits":3,"results":[
            {"hit_title":"Solo Leveling","record":{"series_id":1,"title":"Solo Leveling (Novel)","type":"Novel","rating_votes":9000}},
            {"hit_title":"Solo Leveling","record":{"series_id":2,"title":"Na Honjaman Level Up","type":"Manhwa","bayesian_rating":8.47,"rating_votes":2344}},
            {"hit_title":"Solo Bug Player","record":{"series_id":3,"title":"Solo Bug Player","type":"Manhwa","rating_votes":99999}}
            ]}""",
        )
        val series = ReaderReviews.choose(answer, "Solo Leveling")
        series?.id shouldBe 2
        series?.rating shouldBe 8.47
        ReaderReviews.choose(answer, "Berserk") shouldBe null
    }

    @Test
    fun `Reviews without a name or words do no harm`() {
        val answer = ReaderReviews.json.decodeFromString<ReaderReviews.CommentAnswer>(
            """{"total_hits":2,"results":[
            {"record":{"id":5,"subject":"Good","content":"Nice &quot;art&quot;","author":{"name":"Reader","user_info":null},
            "time_added":{"timestamp":10}},"metadata":{"author_series_rating":null}},
            {"record":{"id":6,"content":null}}
            ]}""",
        )
        val comments = ReaderReviews.read(answer)
        comments.total shouldBe 2
        comments.items shouldBe listOf(ReaderReviews.Comment(5, "Good", "Nice \"art\"", "Reader", null, 10_000))
    }

    @Test
    fun `The stars of the user`() {
        MyReview("a", 3).stars shouldBe "\u2605\u2605\u2605\u2606\u2606"
        MyReviews.key("Solo Leveling") shouldBe MyReviews.key("solo leveling!")
    }
}
