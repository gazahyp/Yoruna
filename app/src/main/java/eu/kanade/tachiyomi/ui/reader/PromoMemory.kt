package eu.kanade.tachiyomi.ui.reader

import kotlinx.serialization.Serializable

/**
 * Knows which pictures were only added by whoever put the chapters online. Those are the same in other chapters of a
 * comic, at the same end of the chapter, which the pages of the comic itself never are.
 *
 * @property comics the pictures of the last chapters of each comic that tell whether something is promotion.
 * @property promos the pictures to leave out, in every comic.
 * @property kept the pictures that the user wants to see anyway.
 */
@Serializable
internal data class PromoMemory(
    val comics: Map<Long, List<Chapter>> = emptyMap(),
    val promos: Set<String> = emptySet(),
    val kept: Set<String> = emptySet(),
) {

    /**
     * @property key the same for all versions of a chapter.
     * @property pages how many pages it has.
     * @property pictures by index of the page.
     */
    @Serializable
    data class Chapter(
        val key: String,
        val source: Long,
        val pages: Int,
        val pictures: Map<Int, String> = emptyMap(),
    ) {

        private fun picturesAt(places: IntRange): Set<String> = places.mapNotNull(pictures::get).toSet()

        /** The pictures that must be promotion when [other] is a different chapter of the same comic. */
        fun promosWith(other: Chapter): Set<String> {
            // The same chapter under another number would look like nothing but promotion
            if (!knowsMiddle() || !other.knowsMiddle()) return emptySet()
            val sameMiddle = picturesAt(middle(pages)) intersect other.picturesAt(middle(other.pages))
            if (sameMiddle.isNotEmpty()) return emptySet()

            val same = (picturesAt(start(pages)) intersect other.picturesAt(start(other.pages))) +
                (picturesAt(end(pages)) intersect other.picturesAt(end(other.pages)))
            return if (same.size <= MAX_PER_CHAPTER) same else emptySet()
        }

        private fun knowsMiddle() = middle(pages).all { it in pictures }
    }

    /**
     * Adds the [picture] at [index] of a chapter with this many [pages], and what it tells about the other chapters.
     */
    fun add(comic: Long, key: String, source: Long, pages: Int, index: Int, picture: String): PromoMemory {
        if (pages < MIN_PAGES || index !in places(pages)) return this
        val chapters = comics[comic].orEmpty()
        val known = chapters.find { it.key == key && it.source == source && it.pages == pages }
        if (known?.pictures?.get(index) == picture) return this

        val chapter = (known ?: Chapter(key, source, pages)).run { copy(pictures = pictures + (index to picture)) }
        val others = chapters.filter { it.key != key }
        return copy(
            comics = (comics - comic + (comic to (others + chapter).takeLast(MAX_CHAPTERS)))
                .entries.toList().takeLast(MAX_COMICS).associate { it.toPair() },
            promos = (promos + (others.flatMap(chapter::promosWith) - kept)).newest(),
        )
    }

    /** Leaves out [picture] from now on. */
    fun hide(picture: String) = copy(promos = (promos + picture).newest(), kept = kept - picture)

    /** Shows [pictures] again, and never takes them for promotion any more. */
    fun keep(pictures: Set<String>) = copy(promos = promos - pictures, kept = (kept + pictures).newest())

    private fun Set<String>.newest() = toList().takeLast(MAX_PICTURES).toSet()

    companion object {
        private const val MIN_PAGES = 5
        private const val PAGES_AT_END = 5
        private const val MAX_PER_CHAPTER = 6
        private const val MAX_CHAPTERS = 5
        private const val MAX_COMICS = 40
        private const val MAX_PICTURES = 300

        private fun middle(pages: Int) = (pages / 2 - 1)..(pages / 2 + 1)

        private fun start(pages: Int) = 0 until minOf(PAGES_AT_END, middle(pages).first)

        private fun end(pages: Int) = maxOf(pages - PAGES_AT_END, middle(pages).last + 1) until pages

        /** Where promotion can be in a chapter with this many [pages]. */
        fun ends(pages: Int): List<Int> = if (pages < MIN_PAGES) (0 until pages).toList() else start(pages) + end(pages)

        /** The pages to look at in a chapter with this many [pages]. */
        fun places(pages: Int): List<Int> = if (pages < MIN_PAGES) ends(pages) else ends(pages) + middle(pages)
    }
}
