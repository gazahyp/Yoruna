package eu.kanade.presentation.webview

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Hides the bars around a page while it is scrolled down, and shows them again on the way up. */
class WebFullScreen(private val now: () -> Long = SystemClock::uptimeMillis) {

    /** The reader asked for the full screen, so it does not end by scrolling. */
    var isPinned by mutableStateOf(false)

    private var isScrolledAway by mutableStateOf(false)
    private var travel = 0f
    private var lastChange = 0L

    val isOn: Boolean
        get() = isPinned || isScrolledAway

    /**
     * @param top how far the page is scrolled, in dp.
     * @param change since the last time, in dp.
     * @param isLong whether the page can still be scrolled without the bars.
     */
    fun onScroll(top: Float, change: Float, isLong: Boolean) {
        if (top <= 0f) return showBars()
        // The page moves by itself when it gets another height
        if (now() - lastChange < SETTLE_MS) {
            travel = 0f
            return
        }
        if ((change > 0) != (travel > 0)) travel = 0f
        travel += change
        if (!isScrolledAway && travel > HIDE_AFTER && isLong) set(true)
        if (isScrolledAway && travel < -SHOW_AFTER) set(false)
    }

    fun showBars() = set(false)

    private fun set(value: Boolean) {
        travel = 0f
        if (value == isScrolledAway) return
        isScrolledAway = value
        lastChange = now()
    }

    private companion object {
        const val HIDE_AFTER = 80f
        const val SHOW_AFTER = 60f
        const val SETTLE_MS = 500L
    }
}
