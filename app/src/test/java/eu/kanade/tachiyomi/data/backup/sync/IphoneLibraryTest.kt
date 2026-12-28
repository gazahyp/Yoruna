package eu.kanade.tachiyomi.data.backup.sync

import eu.kanade.tachiyomi.data.backup.sync.IphoneLibrary.Chapter
import eu.kanade.tachiyomi.data.backup.sync.IphoneLibrary.Comic
import eu.kanade.tachiyomi.data.backup.sync.IphoneLibrary.Entry
import eu.kanade.tachiyomi.data.backup.sync.IphoneLibrary.Known
import eu.kanade.tachiyomi.data.backup.sync.IphoneLibrary.Local
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

class IphoneLibraryTest {

    private val comic = Comic(id = "m", title = "Title")
    private val all = setOf("a", "b", "c")

    /** Android and iPhone around one file, each going through a whole sync as the apps do. */
    private inner class Phones(var android: Known = Known(), var iphone: Entry? = null) {
        var file: Entry? = null
        private var base: Entry? = null
        private var known: Known? = null

        fun syncIphone() {
            iphone = file?.let { iphone?.merged(it) ?: it } ?: iphone
            file = iphone
        }

        fun syncAndroid(
            now: Double,
            savedAt: Double? = null,
            readAt: Map<String, Double> = emptyMap(),
            chapters: Set<String> = all,
        ) {
            val last = readAt.maxByOrNull { it.value }?.key?.let { Chapter(it) }
            val mine = IphoneLibrary.describe(
                base,
                known,
                Local(comic, android, chapters, savedAt, readAt, last),
                now,
            )!!
            val merged = file?.merged(mine) ?: mine
            file = merged
            base = merged
            android = IphoneLibrary.after(android, IphoneLibrary.changes(merged, android, chapters))
            known = android
        }
    }

    @Test
    fun `reads and writes what the iPhone writes`() {
        val text = """{"app":"Yoruna iPhone","version":1,"entries":[{"manga":{"id":"m","origin":"mangaDex",""" +
            """"title":"Title","author":"","summary":"","status":"","tags":[]},"isSaved":true,""" +
            """"readChapters":["b","a"],"pages":{"c":4},"lastChapter":{"id":"c","number":"3","title":"",""" +
            """"language":"id","group":"","date":700000000},"lastRead":800000000.123456,"localChapters":[],""" +
            """"savedChange":799999999.5,"readChanges":{"a":1.5}}]}"""
        val library = IphoneLibrary.parse(text)
        val entry = library.entries.single()
        assertEquals(setOf("a", "b"), entry.readChapters)
        assertEquals(800000000.123456, entry.lastRead)
        assertNull(entry.historyCleared)
        assertEquals(library, IphoneLibrary.parse(IphoneLibrary.write(library)))

        // Swift needs each of these, and no null for the others
        val empty = IphoneLibrary.write(IphoneLibrary(entries = listOf(Entry(comic))))
        listOf("app", "version", "origin", "author", "summary", "status", "tags", "isSaved", "readChapters", "pages")
            .plus("localChapters").forEach { assertTrue("\"$it\":" in empty, it) }
        assertFalse("null" in empty)
        assertThrows(IllegalArgumentException::class.java) { IphoneLibrary.parse("""{"app":"Other","entries":[]}""") }
    }

    @Test
    fun `counts time from 2001`() {
        val instant = Instant.parse("2001-01-02T00:00:00.250Z")
        assertEquals(86400.25, IphoneLibrary.time(instant))
        assertEquals(instant, IphoneLibrary.instant(86400.25))
    }

    @Test
    fun `the first sync joins both`() {
        val phones = Phones(
            android = Known(isSaved = true, read = setOf("a")),
            iphone = Entry(
                comic,
                readChapters = setOf("b"),
                pages = mapOf("c" to 3),
                lastRead = 50.0,
                lastChapter = Chapter("c"),
            ),
        )
        phones.syncIphone()
        phones.syncAndroid(100.0, savedAt = 10.0)
        phones.syncIphone()
        assertEquals(Known(true, setOf("a", "b"), mapOf("c" to 3), 50.0), phones.android)
        assertTrue(phones.iphone!!.isSaved)
        assertEquals(setOf("a", "b"), phones.iphone!!.readChapters)
    }

    @Test
    fun `nothing new leaves the file as it is`() {
        val phones = Phones(
            android = Known(isSaved = true, read = setOf("a")),
            iphone = Entry(comic, readChapters = setOf("b"), lastRead = 50.0001, lastChapter = Chapter("b")),
        )
        phones.syncIphone()
        phones.syncAndroid(100.0, readAt = mapOf("a" to 40.0))
        val file = phones.file
        phones.syncAndroid(200.0, readAt = mapOf("a" to 40.0, "b" to 50.0))
        phones.syncIphone()
        phones.syncAndroid(300.0, readAt = mapOf("a" to 40.0, "b" to 50.0))
        assertEquals(file, phones.file)
    }

    @Test
    fun `what is undone on Android is undone on the iPhone`() {
        val phones = Phones(android = Known(true, setOf("a", "b"), mapOf("c" to 2), 50.0))
        phones.syncAndroid(100.0, savedAt = 10.0, readAt = mapOf("c" to 50.0))
        phones.syncIphone()
        assertEquals("c", phones.iphone!!.lastChapter?.id)

        phones.android = Known(read = setOf("a"), pages = mapOf("c" to 2))
        phones.syncAndroid(200.0)
        phones.syncIphone()
        val iphone = phones.iphone!!
        assertFalse(iphone.isSaved)
        assertEquals(setOf("a"), iphone.readChapters)
        assertEquals(mapOf("c" to 2), iphone.pages)
        assertNull(iphone.lastRead)
        assertNull(iphone.lastChapter)
        phones.syncAndroid(300.0)
        assertEquals(Known(read = setOf("a"), pages = mapOf("c" to 2)), phones.android)
    }

    @Test
    fun `what is undone on the iPhone is undone on Android`() {
        val phones = Phones(android = Known(true, setOf("a", "b"), lastRead = 50.0))
        phones.syncAndroid(100.0, savedAt = 10.0, readAt = mapOf("b" to 50.0))
        phones.syncIphone()
        phones.iphone = phones.iphone!!.let {
            it.copy(
                isSaved = false,
                savedChange = 150.0,
                readChapters = setOf("b"),
                readChanges = it.readChanges.orEmpty() + ("a" to 150.0),
                lastRead = null,
                lastChapter = null,
                historyCleared = 150.0,
            )
        }
        phones.syncIphone()
        phones.syncAndroid(200.0, savedAt = 10.0, readAt = mapOf("b" to 50.0))
        assertEquals(Known(read = setOf("b")), phones.android)

        // And the user wants it back
        phones.android = Known(true, setOf("a", "b"), lastRead = 250.0)
        phones.syncAndroid(300.0, savedAt = 240.0, readAt = mapOf("a" to 250.0))
        phones.syncIphone()
        assertTrue(phones.iphone!!.isSaved)
        assertEquals(setOf("a", "b"), phones.iphone!!.readChapters)
        assertEquals(250.0, phones.iphone!!.lastRead)
    }

    @Test
    fun `keeps what Android does not have, and uses it once it has`() {
        val phones = Phones(
            iphone = Entry(comic, readChapters = setOf("a", "x"), lastRead = 50.0, lastChapter = Chapter("x")),
        )
        phones.syncIphone()
        phones.syncAndroid(100.0)
        assertEquals(Known(read = setOf("a")), phones.android)
        assertEquals(setOf("a", "x"), phones.file!!.readChapters)
        phones.syncAndroid(200.0, chapters = all + "x")
        assertEquals(Known(read = setOf("a", "x"), lastRead = 50.0), phones.android)
        // The source removes a chapter: nobody marked it as unread
        phones.android = phones.android.copy(read = setOf("a"))
        phones.syncAndroid(300.0)
        assertEquals(setOf("a", "x"), phones.file!!.readChapters)
    }

    @Test
    fun `a comic gone from the database is no longer saved`() {
        val base = Entry(comic, isSaved = true, readChapters = setOf("a"), lastRead = 5.0, lastChapter = Chapter("a"))
        val gone = IphoneLibrary.describe(base, Known(true, setOf("a"), lastRead = 5.0), null, 100.0)!!
        assertFalse(gone.isSaved)
        assertNull(gone.lastRead)
        assertEquals(setOf("a"), gone.readChapters)
        // It never was here, such as when the source failed
        assertEquals(base, IphoneLibrary.describe(base, null, null, 100.0))
    }
}
