package eu.kanade.tachiyomi.data.backup.sync

import android.content.Context
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.sync.IphoneLibrary.Entry
import eu.kanade.tachiyomi.data.backup.sync.IphoneLibrary.Known
import eu.kanade.tachiyomi.data.backup.sync.IphoneLibrary.Local
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import logcat.LogPriority
import mihon.domain.database.repository.DatabaseRepository
import mihon.domain.source.interactor.UpdateMangaFromRemote
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.ChapterUpdate
import tachiyomi.domain.chapter.model.NoChaptersException
import tachiyomi.domain.chapter.repository.ChapterRepository
import tachiyomi.domain.history.model.HistoryUpdate
import tachiyomi.domain.history.repository.HistoryRepository
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaUpdate
import tachiyomi.domain.manga.repository.MangaRepository
import tachiyomi.domain.source.service.SourceManager
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlin.time.Clock

/** MangaDex is the only place that both apps read from, so its extension has to be there. */
class NoMangaDexException : Exception()

/** Joins the comics of MangaDex on this phone with those in the sync file of an iPhone. */
@Inject
class IphoneSync(
    private val context: Context,
    private val mangaRepository: MangaRepository,
    private val chapterRepository: ChapterRepository,
    private val historyRepository: HistoryRepository,
    private val sourceManager: SourceManager,
    private val updateMangaFromRemote: UpdateMangaFromRemote,
    private val databaseRepository: DatabaseRepository,
) {
    /** What the last sync left behind. */
    @Serializable
    private data class Memory(
        val library: IphoneLibrary = IphoneLibrary(),
        val known: Map<String, Known> = emptyMap(),
    )

    private class Titles(val mangas: List<Manga>, val chapters: List<Chapter>, val local: Local)

    val isInUse: Boolean get() = memoryFile(context).exists()

    /**
     * [received] is the text of the shared file, or null when it cannot be trusted. [write] gets the new text before
     * this phone changes, and tells if the sync goes on.
     */
    suspend fun sync(received: String?, write: suspend (String) -> Boolean) {
        val sources = sourceManager.getOnlineSources().filter { it.name == "MangaDex" }.associate { it.id to it.lang }
        if (sources.isEmpty()) throw NoMangaDexException()

        val memory = read()
        val file = received?.let(IphoneLibrary::parse) ?: memory.library
        val now = IphoneLibrary.time(Clock.System.now())
        val bases = memory.library.entries.associateBy { it.manga.id }
        val shared = file.entries.associateBy { it.manga.id }
        val titles = titles(sources, memory.known.keys)
        val entries = (bases.keys + shared.keys + titles.keys).sorted().mapNotNull { id ->
            val mine = IphoneLibrary.describe(bases[id], memory.known[id], titles[id]?.local, now)
            val theirs = shared[id]
            when {
                theirs == null -> mine
                mine == null -> theirs
                // The iPhone keeps its own description
                else -> theirs.merged(mine).copy(manga = theirs.manga)
            }
        }
        val library = IphoneLibrary(entries = entries)

        // From here on the file knows what was done on this phone
        val known = titles.mapValuesTo(mutableMapOf()) { (id, title) ->
            title.local.state.copy(missing = memory.known[id]?.missing.orEmpty())
        }
        save(Memory(library, known))
        if (received == null || file.entries != entries) {
            if (!write(IphoneLibrary.write(library))) return
        }

        try {
            val language = entries.mapNotNull { it.lastChapter?.language?.ifEmpty { null } }
                .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            var failures = 0
            entries.filter { it.manga.origin == IphoneLibrary.MANGADEX }.forEach { entry ->
                currentCoroutineContext().ensureActive()
                val result = apply(entry, titles[entry.manga.id], known[entry.manga.id], failures < MAX_FAILURES) {
                    source(sources, entry.lastChapter?.language, language)
                }
                result.known?.let { known[entry.manga.id] = it }
                when (result.isOnline) {
                    true -> failures = 0
                    false -> failures++
                    null -> Unit
                }
            }
        } finally {
            // Unless another file was chosen in the meantime
            if (isInUse) withContext(NonCancellable) { save(Memory(library, known)) }
        }
    }

    private class Applied(val known: Known?, val isOnline: Boolean? = null)

    private suspend fun apply(
        entry: Entry,
        title: Titles?,
        known: Known?,
        mayFetch: Boolean,
        source: () -> Long,
    ): Applied {
        if (title == null && !entry.isSaved && entry.lastRead == null) return Applied(null)
        val mangas = title?.mangas ?: mangaRepository.insertNetworkManga(listOf(entry.manga.toManga(source())))
        var state = known ?: Known()
        var chapters = title?.chapters ?: chaptersOf(mangas)
        var ids = chapters.mapNotNullTo(mutableSetOf()) { it.mangaDexId }

        val wanted = entry.readChapters + entry.pages.keys + listOfNotNull(entry.lastChapter?.id) - state.missing
        var isOnline: Boolean? = null
        if (mayFetch && (title == null || !ids.containsAll(wanted))) {
            val problems = mangas.mapNotNull { manga ->
                updateMangaFromRemote(manga, fetchDetails = !manga.initialized, fetchChapters = true).exceptionOrNull()
            }
            currentCoroutineContext().ensureActive()
            isOnline = problems.all { it is NoChaptersException || (it is HttpException && it.code == 404) }
            chapters = chaptersOf(mangas)
            ids = chapters.mapNotNullTo(mutableSetOf()) { it.mangaDexId }
            if (isOnline) state = state.copy(missing = state.missing + wanted - ids)
        }

        val changes = IphoneLibrary.changes(entry, state, ids)
        chapterRepository.updateAll(
            chapters.mapNotNull { chapter ->
                val id = chapter.mangaDexId
                when (id) {
                    in changes.read -> ChapterUpdate(chapter.id) { read = true }
                    in changes.unread -> ChapterUpdate(chapter.id) {
                        read = false
                        lastPageRead = changes.pages[id] ?: 0
                    }
                    in changes.pages -> ChapterUpdate(chapter.id) { lastPageRead = changes.pages[id] }
                    else -> null
                }
            },
        )
        if (changes.clearsHistory) mangas.forEach { historyRepository.resetHistoryByMangaId(it.id) }
        if (changes.lastRead != null) {
            val chapter = chapters.first { it.mangaDexId == entry.lastChapter?.id }
            historyRepository.upsertHistory(HistoryUpdate(chapter.id, IphoneLibrary.instant(changes.lastRead), 0))
        }
        when (changes.isSaved) {
            true -> {
                val time = entry.savedChange?.let(IphoneLibrary::instant) ?: Clock.System.now()
                // The list of a source can hold the same comic in a language that nobody reads here
                val inUse = chapters.filter { it.mangaDexId == entry.lastChapter?.id }.map { it.mangaId }
                val wanted = source()
                val manga = mangas.maxWith(
                    compareBy({ it.id in inUse }, { it.initialized }, { it.source == wanted }),
                )
                mangaRepository.update(MangaUpdate(manga.id) { favoriteAt = time })
            }
            false -> mangas.filter { it.favorite }.forEach { manga ->
                mangaRepository.update(MangaUpdate(manga.id) { favoriteAt = null })
            }
            null -> Unit
        }
        return Applied(IphoneLibrary.after(state, changes), isOnline)
    }

    /** The comics of MangaDex in the database by their id there. One can be in several languages. */
    private suspend fun titles(sources: Map<Long, String>, known: Set<String>): Map<String, Titles> {
        val found = (mangaRepository.getFavorites() + mangaRepository.getReadMangaNotInLibrary())
            .filter { it.source in sources && it.mangaDexId != null }
        // Those that were taken out of the library without ever being read
        val others = (known - found.mapNotNullTo(mutableSetOf()) { it.mangaDexId }).flatMap { id ->
            sources.keys.mapNotNull { mangaRepository.getMangaByUrlAndSourceId("/manga/$id", it) }
        }
        val mangas = (found + others).distinctBy { it.id }
        val ids = mangas.map { it.id }
        val chapters = ids.chunked(500).flatMap { chapterRepository.getChaptersByMangaIds(it).values }.flatten()
            .groupBy { it.mangaId }
        val history = ids.chunked(500).flatMap { historyRepository.getHistoryByMangaIds(it).values }.flatten()
            .mapNotNull { item -> item.readAt?.let { item.chapterId to IphoneLibrary.time(it) } }.toMap()
        return mangas.groupBy { it.mangaDexId!! }.mapValues { (_, group) ->
            val items = group.flatMap { chapters[it.id].orEmpty() }.filter { it.mangaDexId != null }
            val last = items.filter { it.id in history }.maxByOrNull { history.getValue(it.id) }
            val languages = group.associate { it.id to sources.getValue(it.source) }
            Titles(group, items, local(group, items, history, last, last?.let { languages[it.mangaId] }))
        }
    }

    private fun local(
        mangas: List<Manga>,
        chapters: List<Chapter>,
        history: Map<Long, Double>,
        last: Chapter?,
        language: String?,
    ): Local {
        val read = chapters.filter { it.read }.mapTo(mutableSetOf()) { it.mangaDexId!! }
        return Local(
            manga = mangas.first().toComic(),
            state = Known(
                isSaved = mangas.any { it.favorite },
                read = read,
                pages = chapters.filter { it.lastPageRead > 0 && it.mangaDexId !in read }
                    .associate { it.mangaDexId!! to it.lastPageRead },
                lastRead = last?.let { history[it.id] },
            ),
            chapters = chapters.mapTo(mutableSetOf()) { it.mangaDexId!! },
            savedAt = mangas.mapNotNull { it.favoriteAt }.filter { it > Manga.UNKNOWN_FAVORITE_AT }.maxOrNull()
                ?.let(IphoneLibrary::time),
            readAt = chapters.mapNotNull { chapter -> history[chapter.id]?.let { chapter.mangaDexId!! to it } }.toMap(),
            lastChapter = last?.let {
                IphoneLibrary.Chapter(
                    id = it.mangaDexId!!,
                    number = when {
                        !it.isRecognizedNumber -> ""
                        it.chapterNumber % 1.0 == 0.0 -> it.chapterNumber.toLong().toString()
                        else -> it.chapterNumber.toString()
                    },
                    language = if (language.orEmpty().startsWith("zh")) "zh" else language.orEmpty(),
                    group = it.scanlator.orEmpty(),
                    date = it.dateUpload?.let(IphoneLibrary::time),
                )
            },
        )
    }

    private suspend fun chaptersOf(mangas: List<Manga>) =
        mangas.flatMap { chapterRepository.getChapterByMangaId(it.id) }.filter { it.mangaDexId != null }

    private fun source(sources: Map<Long, String>, vararg languages: String?): Long {
        val wanted = languages.filterNotNull() + Locale.getDefault().toLanguageTag().substringBefore('-') + "en"
        return wanted.map { LANGUAGES[it] ?: it }
            .firstNotNullOfOrNull { language -> sources.entries.firstOrNull { it.value == language }?.key }
            ?: sources.keys.first()
    }

    private fun Manga.toComic() = IphoneLibrary.Comic(
        id = mangaDexId!!,
        title = title,
        author = author.orEmpty(),
        summary = description.orEmpty().substringBefore("\n---").trim(),
        status = STATUS.entries.firstOrNull { it.value.toLong() == status }?.key.orEmpty(),
        tags = genre.orEmpty(),
        cover = thumbnailUrl,
    )

    private fun IphoneLibrary.Comic.toManga(source: Long) = Manga.create().copy(
        source = source,
        url = "/manga/$id",
        title = title,
        author = author.ifEmpty { null },
        description = summary.ifEmpty { null },
        genre = tags.ifEmpty { null },
        status = (STATUS[status] ?: SManga.UNKNOWN).toLong(),
        thumbnailUrl = cover,
    )

    private fun read(): Memory = try {
        memoryFile(context).takeIf { it.exists() }?.let { json.decodeFromString<Memory>(it.readText()) }
    } catch (e: Exception) {
        logcat(LogPriority.WARN, e)
        null
    } ?: Memory()

    private suspend fun save(memory: Memory) {
        // Would the database fall behind the memory, then what it lost would look like it was removed by hand
        databaseRepository.flush()
        val file = memoryFile(context)
        val part = File(file.path + ".part")
        part.writeText(json.encodeToString(memory))
        if (!part.renameTo(file)) throw IOException("Cannot keep the state of the sync")
    }

    companion object {
        private const val MAX_FAILURES = 3
        private val json = Json { ignoreUnknownKeys = true }

        // As the iPhone app shows them
        private val STATUS = mapOf(
            "Berjalan" to SManga.ONGOING,
            "Tamat" to SManga.COMPLETED,
            "Hiatus" to SManga.ON_HIATUS,
            "Dihentikan" to SManga.CANCELLED,
        )

        // By the names that the iPhone and Android use
        private val LANGUAGES = mapOf("zh" to "zh-Hans", "in" to "id")

        private val MANGA_URL = Regex("^/(?:manga|title)/([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})")
        private val CHAPTER_URL = Regex("^/chapter/([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})")

        private val Manga.mangaDexId get() = MANGA_URL.find(url)?.groupValues?.get(1)
        private val Chapter.mangaDexId get() = CHAPTER_URL.find(url)?.groupValues?.get(1)

        private fun memoryFile(context: Context) = File(context.filesDir, "sync_iphone.json")

        /** The next file starts from nothing. */
        fun forget(context: Context) {
            memoryFile(context).delete()
        }
    }
}
