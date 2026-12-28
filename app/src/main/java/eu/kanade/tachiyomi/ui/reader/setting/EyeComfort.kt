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

    /** Null when there is nothing to draw at [time]. */
    fun colorAt(time: LocalTime): Color? {
        val part = partOfNight(time)
        return if (this == OFF || part == 0f) null else lerp(Color.White, color, part)
    }

    companion object {
        private const val HOUR = 60f
        private const val START = 19 * HOUR
        private const val END = 6 * HOUR

        /** Comes up from 19:00 to 20:00 and goes from 05:00 to 06:00, so that nobody sees it switch. */
        internal fun partOfNight(time: LocalTime): Float {
            val minute = time.toSecondOfDay() / 60f
            return if (minute >= END && minute < START) {
                0f
            } else if (minute >= START) {
                ((minute - START) / HOUR).coerceAtMost(1f)
            } else {
                ((END - minute) / HOUR).coerceAtMost(1f)
            }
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
