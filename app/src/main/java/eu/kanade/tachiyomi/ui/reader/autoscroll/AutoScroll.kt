package eu.kanade.tachiyomi.ui.reader.autoscroll

import kotlin.math.pow
import kotlin.math.roundToInt

/** Speed maths for hands-free reading. Speeds go from [MIN_SPEED] to [MAX_SPEED]. */
object AutoScroll {
    const val MIN_SPEED = 1
    const val MAX_SPEED = 10
    const val DEFAULT_SPEED = 4

    private const val SLOWEST_DP_PER_SECOND = 24f
    private const val DP_PER_SECOND_STEP = 28f
    private const val SLOWEST_PAGE_SECONDS = 20.0
    private const val FASTEST_PAGE_SECONDS = 2.0
    private const val NANOS_PER_SECOND = 1_000_000_000L

    // A longer frame means the app was busy, and catching up would make the strip jump
    private const val MAX_FRAME_NANOS = NANOS_PER_SECOND / 10

    fun coerceSpeed(speed: Int): Int = speed.coerceIn(MIN_SPEED, MAX_SPEED)

    /** How fast a long strip moves. */
    fun dpPerSecond(speed: Int): Float {
        return SLOWEST_DP_PER_SECOND + DP_PER_SECOND_STEP * (coerceSpeed(speed) - MIN_SPEED)
    }

    /** How long one page stays when pages are turned one by one. */
    fun pageDurationNanos(speed: Int): Long {
        val fraction = (coerceSpeed(speed) - MIN_SPEED).toDouble() / (MAX_SPEED - MIN_SPEED)
        val seconds = SLOWEST_PAGE_SECONDS * (FASTEST_PAGE_SECONDS / SLOWEST_PAGE_SECONDS).pow(fraction)
        return (seconds * NANOS_PER_SECOND).toLong()
    }

    /** [pageDurationNanos] in whole seconds, to show to the user. */
    fun pageSeconds(speed: Int): Int = (pageDurationNanos(speed).toDouble() / NANOS_PER_SECOND).roundToInt()

    fun paceOf(speed: Int): Pace = when (coerceSpeed(speed)) {
        in MIN_SPEED..3 -> Pace.RELAXED
        in 4..6 -> Pace.NORMAL
        in 7..8 -> Pace.FAST
        else -> Pace.VERY_FAST
    }

    /** Name for a group of speeds. */
    enum class Pace { RELAXED, NORMAL, FAST, VERY_FAST }

    fun frameNanos(previous: Long, now: Long): Long = (now - previous).coerceIn(0, MAX_FRAME_NANOS)

    /** Turns elapsed time into whole pixels and keeps the rest, so slow speeds still move evenly. */
    class StripMotion(private val density: Float) {
        private var remainder = 0f

        fun advance(elapsedNanos: Long, speed: Int): Int {
            val exact = dpPerSecond(speed) * density * elapsedNanos / NANOS_PER_SECOND + remainder
            val whole = exact.toInt()
            remainder = exact - whole
            return whole
        }
    }
}
