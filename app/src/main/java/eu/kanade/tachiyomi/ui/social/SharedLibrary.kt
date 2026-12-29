package eu.kanade.tachiyomi.ui.social

import android.content.Context
import android.content.Intent
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.tachiyomi.ui.manga.Recommendations
import eu.kanade.tachiyomi.util.storage.DiskUtil
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.toShareIntent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import mihon.domain.source.interactor.UpdateMangaFromRemote
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.interactor.CreateCategoryWithName
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetMangaCategories
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.source.local.LocalSource
import tachiyomi.source.local.isLocal
import java.io.File

/** Makes lists of comics for a friend, and adds the ones that a friend sent. */
@Inject
@SingleIn(AppScope::class)
class SharedLibrary(
    private val context: Context,
    private val sourceManager: SourceManager,
    private val getLibraryManga: GetLibraryManga,
    private val getCategories: GetCategories,
    private val createCategoryWithName: CreateCategoryWithName,
    private val setMangaCategories: SetMangaCategories,
    private val networkToLocalManga: NetworkToLocalManga,
    private val updateManga: UpdateManga,
    private val updateMangaFromRemote: UpdateMangaFromRemote,
    @AppCoroutineScope private val appScope: CoroutineScope,
) {
    enum class State {
        /** Can be added. */
        New,

        /** The title is in the library from another source. */
        Similar,

        /** This one is already in the library. */
        Known,

        /** The source of the friend is not installed here. */
        NoSource,
    }

    data class Item(val comic: SharedComics.Comic, val source: SharedComics.Source, val state: State)

    suspend fun listOf(name: String, owner: String, comics: List<Manga>): SharedComics {
        return SharedComics.list(
            name = name,
            owner = owner,
            comics = comics.filterNot { it.isLocal() }.map { manga ->
                val source = sourceManager.getOrStub(manga.source)
                Triple(manga.title, manga.url, SharedComics.Source(source.id, source.name))
            },
        )
    }

    suspend fun check(list: SharedComics): List<Item> = withContext(Dispatchers.Default) {
        val library = getLibraryManga.await().map { it.manga }
        val known = library.map { it.source to it.url }.toSet()
        val titles = library.map { Recommendations.normalize(it.title) }.toSet()
        list.comics.distinctBy { it.source to it.url }.mapNotNull { comic ->
            val source = list.sourceOf(comic) ?: return@mapNotNull null
            val state = when {
                (source.id to comic.url) in known -> State.Known
                source.id == LocalSource.ID || sourceManager.get(source.id) == null -> State.NoSource
                Recommendations.normalize(comic.title) in titles -> State.Similar
                else -> State.New
            }
            Item(comic, source, state)
        }
    }

    /** Adds the comics at once. Their covers and chapters come in later, one after the other. */
    suspend fun add(items: List<Item>, categoryName: String) = withContext(Dispatchers.IO) {
        val name = categoryName.trim()
        val category = if (name.isEmpty()) {
            null
        } else {
            findCategory(name) ?: run {
                createCategoryWithName.await(name)
                findCategory(name)
            }
        }
        val added = items.map { item ->
            val manga = networkToLocalManga(
                Manga.create().copy(url = item.comic.url, title = item.comic.title, source = item.source.id),
            )
            updateManga.awaitUpdateFavorite(manga.id, true)
            setMangaCategories.await(manga.id, listOfNotNull(category))
            manga
        }
        appScope.launch(Dispatchers.IO) {
            added.forEach { manga ->
                // The next library update tries again what fails here
                updateMangaFromRemote(manga, fetchDetails = true, fetchChapters = true)
                    .onFailure { logcat(LogPriority.WARN, it) }
            }
        }
    }

    private suspend fun findCategory(name: String): Long? {
        return getCategories.await().find { !it.isSystemCategory && it.name.equals(name, ignoreCase = true) }?.id
    }

    suspend fun shareFile(list: SharedComics): Intent = withContext(Dispatchers.IO) {
        val name = DiskUtil.buildValidFilename(list.name.ifBlank { "Yoruna" })
        val file = File(folder(), "$name.${SharedComics.EXTENSION}")
        file.writeBytes(list.toBytes())
        file.getUriCompat(context).toShareIntent(context, "application/octet-stream")
    }

    /** Keeps a received list for its screen, because it can be too big for the state of a screen. */
    suspend fun keep(list: SharedComics) = withContext(Dispatchers.IO) { received().writeBytes(list.toBytes()) }

    suspend fun kept(): SharedComics? = withContext(Dispatchers.IO) {
        received().takeIf { it.exists() }?.let { SharedComics.parse(it.readBytes()) }
    }

    private fun received() = File(folder(), ".received")

    private fun folder() = File(context.cacheDir, "shared_lists").apply { mkdirs() }
}
