package eu.kanade.tachiyomi.ui.reader.viewer.navigation

import android.graphics.RectF
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation

/**
 * Within reach of the thumb of the hand that holds the phone, here the right one
 * +---+---+---+
 * | M | M | M |   P: Previous
 * +---+---+---+
 * | M | M | P |   M: Menu
 * +---+---+---+
 * | M | N | N |   N: Next
 * +---+---+---+
 */
class ThumbNavigation(isLeft: Boolean) : ViewerNavigation() {

    override var regionList: List<Region> = listOf(
        Region(
            rectF = if (isLeft) RectF(0f, 0.66f, 0.66f, 1f) else RectF(0.33f, 0.66f, 1f, 1f),
            type = NavigationRegion.NEXT,
        ),
        Region(
            rectF = if (isLeft) RectF(0f, 0.33f, 0.33f, 0.66f) else RectF(0.66f, 0.33f, 1f, 0.66f),
            type = NavigationRegion.PREV,
        ),
    )

    /** Turned around they would be out of reach. */
    override fun getRegions(): List<Region> = regionList
}
