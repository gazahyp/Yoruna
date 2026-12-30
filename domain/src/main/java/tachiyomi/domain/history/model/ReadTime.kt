package tachiyomi.domain.history.model

import kotlin.time.Instant

/**
 * How long one chapter was read.
 *
 * @param readAt when it was read last.
 * @param readDuration in milliseconds, over all the times it was read.
 */
data class ReadTime(
    val mangaId: Long,
    val readAt: Instant,
    val readDuration: Long,
)
