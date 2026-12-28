package eu.kanade.tachiyomi.ui.reader.setting

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import dev.icerock.moko.resources.StringResource
import tachiyomi.i18n.MR
import java.time.LocalTime

/** Warm light over the pages in the evening and at night. The color is multiplied, so black stays black. */
enum class NightFilter(val titleRes: StringResource, private val color: Color) {
    OFF(MR.strings.off, Color.White),
    LIGHT(MR.strings.night_filter_light, Color(0xFFFFE6C8)),
    MEDIUM(MR.strings.night_filter_medium, Color(0xFFFFD29C)),
    STRONG(MR.strings.night_filter_strong, Color(0xFFFFB870)),
    ;

    /** Null when there is nothing to draw at [time]. The night goes from [start] to [end], in minutes of the day. */
    fun colorAt(time: LocalTime, start: Int = DEFAULT_START, end: Int = DEFAULT_END): Color? {
        val part = partOfNight(time, start, end)
        return if (this == OFF || part == 0f) null else lerp(Color.White, color, part)
    }

    companion object {
        const val DEFAULT_START = 19 * 60
        const val DEFAULT_END = 6 * 60
        private const val DAY = 24 * 60
        private const val HOUR = 60f

        /**
         * Comes up in the first hour and goes in the last one, so that nobody sees it switch. A short night does that
         * faster. It lasts all day when it ends at the time it starts.
         */
        internal fun partOfNight(time: LocalTime, start: Int = DEFAULT_START, end: Int = DEFAULT_END): Float {
            val length = (end - start).mod(DAY)
            if (length == 0) return 1f
            val since = (time.toSecondOfDay() / 60f - start).mod(DAY.toFloat())
            if (since >= length) return 0f
            val change = minOf(HOUR, length / 4f)
            return (minOf(since, length - since) / change).coerceAtMost(1f)
        }
    }
}

/** Counts how long the user reads without a rest. */
class EyeBreak {

    private var readMillis = 0L
    private var lastTick: Long? = null

    /**
     * Call this again and again while the reader is open.
     *
     * @return true when it is time to look away for a moment.
     */
    fun tick(now: Long, everyMinutes: Int): Boolean {
        val passed = lastTick?.let { now - it }
        lastTick = now
        when {
            passed == null -> Unit
            passed >= REST -> readMillis = 0
            // Between this and a rest the reader was closed for a moment. That neither counts as reading nor as rest.
            passed <= LONGEST_STEP -> readMillis += passed
        }
        if (everyMinutes <= 0 || readMillis < everyMinutes * 60_000L) return false
        readMillis = 0
        return true
    }

    companion object {
        const val STEP = 15_000L
        private const val LONGEST_STEP = 2 * STEP
        private const val REST = 5 * 60_000L
    }
}
