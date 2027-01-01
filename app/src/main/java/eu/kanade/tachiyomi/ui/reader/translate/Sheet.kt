package eu.kanade.tachiyomi.ui.reader.translate

import kotlinx.coroutines.CompletableDeferred

/**
 * Puts small pictures next to each other on larger ones. Reading the text of a small picture takes nearly as long as
 * that of a large one, so reading many of them at once is a lot faster.
 */
object Sheet {

    /** Where a picture goes, and [sheet] tells on which one of the large pictures. */
    data class Place(val sheet: Int, val left: Int, val top: Int)

    /** Space between the pictures, so that their texts are not taken for one. */
    const val GAP = 64
    private const val MAX_WIDTH = 1600
    private const val MAX_HEIGHT = 2000

    /** Places for pictures of these [sizes], which are width and height, in the same order. */
    fun pack(sizes: List<Pair<Int, Int>>): List<Place> {
        val places = arrayOfNulls<Place>(sizes.size)
        var sheet = 0
        var left = 0
        var top = 0
        var rowHeight = 0
        // Pictures of about the same height make full rows
        sizes.indices.sortedByDescending { sizes[it].second }.forEach { index ->
            val (width, height) = sizes[index]
            if (left > 0 && left + width > MAX_WIDTH) {
                top += rowHeight + GAP
                left = 0
                rowHeight = 0
            }
            if (top > 0 && top + height > MAX_HEIGHT) {
                sheet++
                left = 0
                top = 0
                rowHeight = 0
            }
            places[index] = Place(sheet, left, top)
            left += width + GAP
            rowHeight = maxOf(rowHeight, height)
        }
        return places.map { it!! }
    }
}

/**
 * Collects the questions of [workers] that run side by side, and answers them together once all of them wait.
 *
 * @param answer gives an answer to each question, in the same order.
 */
class Together<Q, A>(private var workers: Int, private val answer: suspend (List<Q>) -> List<A>) {

    private var questions = mutableListOf<Pair<Q, CompletableDeferred<A>>>()

    suspend fun ask(question: Q): A {
        val reply = CompletableDeferred<A>()
        val all = synchronized(this) {
            questions += question to reply
            takeIfAllWait()
        }
        answerAll(all)
        return reply.await()
    }

    /** Has to be called by each worker that has no more questions. */
    suspend fun leave() {
        val all = synchronized(this) {
            workers--
            takeIfAllWait()
        }
        answerAll(all)
    }

    private fun takeIfAllWait(): List<Pair<Q, CompletableDeferred<A>>> {
        if (questions.size < workers) return emptyList()
        return questions.also { questions = mutableListOf() }
    }

    private suspend fun answerAll(all: List<Pair<Q, CompletableDeferred<A>>>) {
        if (all.isEmpty()) return
        // When this fails, the scope of the workers ends, and with it all who wait
        all.zip(answer(all.map { it.first })) { (_, reply), found -> reply.complete(found) }
    }
}
