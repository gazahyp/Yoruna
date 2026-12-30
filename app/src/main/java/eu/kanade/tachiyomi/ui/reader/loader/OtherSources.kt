package eu.kanade.tachiyomi.ui.reader.loader

import android.util.LruCache
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.chapter.model.copyFromSChapter
import eu.kanade.domain.chapter.model.toSChapter
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.cache.ChapterCache
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.manga.Recommendations
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull
import tachiyomi.core.common.util.system.logcat
import tachiyomi.data.chapter.ChapterSanitizer
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.service.ChapterRecognition
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds

/**
 * Finds a chapter in the other installed sources, for when its own source can't open it. Nothing in the library
 * changes: only the pages come from somewhere else, while the progress stays with the chapter that was asked for.
 */
@Inject
@SingleIn(AppScope::class)
class OtherSources(
    private val sourceManager: SourceManager,
    private val sourcePreferences: SourcePreferences,
    private val chapterCache: ChapterCache,
) {

    /** A comic as [source] has it. */
    class Place(val source: HttpSource, val chapters: List<Chapter>)

    /** The [chapter] at [place] that is the same as the one that couldn't be opened. */
    class Match(val place: Place, val chapter: Chapter) {
        val source: HttpSource
            get() = place.source
    }

    /** Where comics were found since the app was started, so that their next chapters don't need a search. */
    private val places = LruCache<Long, Place>(MAX_PLACES)

    /**
     * The sources to ask about a comic of [source], without the [tried] ones: those in its language, then the others.
     */
    suspend fun candidates(source: Source, tried: Set<Long>): List<List<HttpSource>> {
        val languages = sourcePreferences.enabledLanguages.get()
        val disabled = sourcePreferences.disabledSources.get()
        val pinned = sourcePreferences.pinnedSources.get()
        return sourceManager.getOnlineSources()
            .filter { it.id != source.id && it.id !in tried }
            .filter { it.lang in languages && it.id.toString() !in disabled }
            .sortedByDescending { it.id.toString() in pinned }
            .partition { it.lang == source.lang || it.lang == "all" }
            .toList()
            .filter { it.isNotEmpty() }
    }

    /**
     * Asks the [candidates] for [chapter] of [manga], several at a time. The first one that has it is taken, as the
     * reader is waiting.
     */
    suspend fun find(candidates: List<List<HttpSource>>, manga: Manga, chapter: Chapter): Match? {
        return candidates
            .firstNotNullOfOrNull { sources ->
                withTimeoutOrNull(SEARCH_TIMEOUT) {
                    sources.asFlow()
                        .flatMapMerge(PARALLEL_SEARCHES) { source -> flow { emit(search(source, manga, chapter)) } }
                        .firstOrNull { it != null }
                }
            }
            ?.also { places.put(manga.id, it.place) }
    }

    /** Whether another chapter of [manga] was found somewhere else before. */
    fun hasPlace(manga: Manga): Boolean = places.get(manga.id) != null

    /** Looks for [chapter] only where another chapter of [manga] was found before, unless that was already [tried]. */
    suspend fun findAgain(manga: Manga, chapter: Chapter, tried: Set<Long> = emptySet()): Match? {
        val place = places.get(manga.id)?.takeIf { it.source.id !in tried } ?: return null
        return ask(place.source) { open(place, chapter) }
    }

    private suspend fun search(source: HttpSource, manga: Manga, chapter: Chapter): Match? = ask(source) {
        findComics(source, manga.title).firstNotNullOfOrNull { comic ->
            open(Place(source, getChapters(source, comic)), chapter)
        }
    }

    /** Runs [question], which counts as not found when [source] is slow, broken or wants something first. */
    private suspend fun ask(source: HttpSource, question: suspend () -> Match?): Match? {
        return try {
            withTimeoutOrNull(SOURCE_TIMEOUT) { question() }
        } catch (e: Throwable) {
            currentCoroutineContext().ensureActive()
            logcat { "${source.name} can't help: ${e.message}" }
            null
        }
    }

    private suspend fun findComics(source: HttpSource, title: String): List<SManga> {
        queries(title).forEach { query ->
            val comics = source.getSearchManga(1, query, source.getFilterList()).mangas
                .filter { Recommendations.isSame(it.title, title) }
            if (comics.isNotEmpty()) {
                val name = Recommendations.normalize(title)
                return comics.sortedByDescending { Recommendations.normalize(it.title) == name }.take(MAX_COMICS)
            }
        }
        return emptyList()
    }

    private suspend fun getChapters(source: HttpSource, comic: SManga): List<Chapter> {
        val update = source.getMangaUpdate(comic, emptyList(), fetchDetails = false, fetchChapters = true)
        val chapters = update.chapters
            .distinctBy { it.url }
            .map { toChapter(source, comic, it) }
        return chapters.zip(ChapterRecognition.parseChapterNumbers(comic.title, chapters)) { chapter, numbering ->
            chapter.copy(chapterNumber = numbering.chapter?.let(ChapterRecognition::toDouble) ?: -1.0)
        }
    }

    private fun toChapter(source: HttpSource, comic: SManga, sChapter: SChapter): Chapter {
        @Suppress("DEPRECATION")
        source.prepareNewChapter(sChapter, comic)
        return Chapter.create()
            .copyFromSChapter(sChapter)
            // The page list is cached by this id and the address, which another source may use as well
            .copy(mangaId = source.id, name = with(ChapterSanitizer) { sChapter.name.sanitize(comic.title) })
    }

    /** Checks that [place] really has pages for [chapter]. They go into the cache, for when it opens. */
    private suspend fun open(place: Place, chapter: Chapter): Match? {
        val same = pick(chapter, place.chapters) ?: return null
        val pages = place.source.getPageList(same.toSChapter()).map { Page(it.index, it.url, it.imageUrl) }
        if (pages.isEmpty()) return null
        chapterCache.putPageListToCache(same, pages)
        return Match(place, same)
    }

    companion object {
        private const val MAX_PLACES = 10
        private const val MAX_COMICS = 2
        private const val PARALLEL_SEARCHES = 5
        private val SOURCE_TIMEOUT = 20.seconds
        private val SEARCH_TIMEOUT = 60.seconds

        private const val SHORT_QUERY_WORDS = 5
        private const val SAME_NUMBER = 0.001

        private val punctuation = Regex("""[^\p{L}\p{M}\p{N}\s]+""")
        private val whitespace = Regex("""\s+""")

        /**
         * What to search for: the title, then only the first words of its longest part, as some sites find nothing
         * when a sign or one of many words is different.
         */
        internal fun queries(title: String): List<String> {
            val name = Recommendations.clean(title)
            val part = name.split(punctuation).maxBy { it.length }
                .split(whitespace)
                .filter { it.isNotEmpty() }
                .take(SHORT_QUERY_WORDS)
                .joinToString(" ")
            return listOf(name, part).filter { it.isNotEmpty() }.distinct()
        }

        /**
         * The one of [chapters] that is the same as [wanted]: by its number, never by one that is only close, or by
         * its name when it has no number.
         */
        internal fun pick(wanted: Chapter, chapters: List<Chapter>): Chapter? {
            val same = if (wanted.isRecognizedNumber) {
                chapters.filter { abs(it.chapterNumber - wanted.chapterNumber) < SAME_NUMBER }
            } else {
                val name = normalize(wanted.name)
                chapters.filter { name.isNotEmpty() && normalize(it.name) == name }
            }
            return same.firstOrNull { it.scanlator != null && it.scanlator == wanted.scanlator } ?: same.firstOrNull()
        }

        private fun normalize(name: String): String = name.lowercase().filter { it.isLetterOrDigit() }
    }
}
