package eu.kanade.tachiyomi.ui.base.delegate

import android.app.Activity
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.tachiyomi.R
import mihon.app.di.appGraph

interface ThemingDelegate {
    fun applyAppTheme(activity: Activity)

    companion object {
        fun getThemeResIds(appTheme: AppTheme, isAmoled: Boolean): List<Int> {
            return buildList(2) {
                add(themeResources.getOrDefault(appTheme, R.style.Theme_Tachiyomi))
                if (isAmoled) add(R.style.ThemeOverlay_Tachiyomi_Amoled)
            }
        }
    }
}

class ThemingDelegateImpl : ThemingDelegate {
    override fun applyAppTheme(activity: Activity) {
        val uiPreferences = activity.appGraph.uiPreferences
        ThemingDelegate.getThemeResIds(uiPreferences.appTheme.get(), uiPreferences.themeDarkAmoled.get())
            .forEach(activity::setTheme)
    }
}

private val themeResources: Map<AppTheme, Int> = mapOf(
    AppTheme.KACA_MALAM to R.style.Theme_Tachiyomi_KacaMalam,
    AppTheme.HALLOWEEN to R.style.Theme_Tachiyomi_Halloween,
    AppTheme.SNOW to R.style.Theme_Tachiyomi_Snow,
    AppTheme.OCEAN to R.style.Theme_Tachiyomi_Ocean,
    AppTheme.SAKURA to R.style.Theme_Tachiyomi_Sakura,
    AppTheme.AURORA to R.style.Theme_Tachiyomi_Aurora,
    AppTheme.SUNSET to R.style.Theme_Tachiyomi_Sunset,
    AppTheme.GALAXY to R.style.Theme_Tachiyomi_Galaxy,
    AppTheme.FOREST to R.style.Theme_Tachiyomi_Forest,
    AppTheme.CHRISTMAS to R.style.Theme_Tachiyomi_Christmas,
    AppTheme.LAVA to R.style.Theme_Tachiyomi_Lava,
    AppTheme.COFFEE to R.style.Theme_Tachiyomi_Coffee,
)
