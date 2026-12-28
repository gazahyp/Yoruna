package eu.kanade.tachiyomi.ui.music

/** When the music stops by itself. */
sealed interface SleepTimer {
    /** Seconds until the music has to stop, 0 for now, or null when that isn't near yet. */
    fun stopsIn(track: MusicTrack?, now: Long): Double?

    /** @param end in milliseconds, on the same clock as `now`. */
    data class After(val minutes: Int, val end: Long) : SleepTimer {
        override fun stopsIn(track: MusicTrack?, now: Long): Double? = 0.0.takeIf { now >= end }

        fun minutesLeft(now: Long): Int = ((end - now + 59_999) / 60_000).toInt().coerceAtLeast(1)
    }

    data class EndOfSong(val title: String) : SleepTimer {
        override fun stopsIn(track: MusicTrack?, now: Long): Double? {
            if (track == null) return null
            if (track.title != title) return 0.0
            if (track.duration <= 0 || !track.isPlaying) return null
            // Just before the end, or a repeated song would start again
            return (track.duration - track.position).takeIf {
                it <= NEAR_SECONDS
            }?.minus(EARLY_SECONDS)?.coerceAtLeast(0.0)
        }
    }

    private companion object {
        const val NEAR_SECONDS = 3.0
        const val EARLY_SECONDS = 0.3
    }
}
