package eu.kanade.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.presentation.theme.colorscheme.AuroraColorScheme
import eu.kanade.presentation.theme.colorscheme.BaseColorScheme
import eu.kanade.presentation.theme.colorscheme.ChristmasColorScheme
import eu.kanade.presentation.theme.colorscheme.CoffeeColorScheme
import eu.kanade.presentation.theme.colorscheme.ForestColorScheme
import eu.kanade.presentation.theme.colorscheme.GalaxyColorScheme
import eu.kanade.presentation.theme.colorscheme.HalloweenColorScheme
import eu.kanade.presentation.theme.colorscheme.KacaMalamColorScheme
import eu.kanade.presentation.theme.colorscheme.LavaColorScheme
import eu.kanade.presentation.theme.colorscheme.OceanColorScheme
import eu.kanade.presentation.theme.colorscheme.SakuraColorScheme
import eu.kanade.presentation.theme.colorscheme.SnowColorScheme
import eu.kanade.presentation.theme.colorscheme.SunsetColorScheme
import mihon.app.di.appGraph
import tachiyomi.presentation.core.components.glass.LocalGlassBlur
import tachiyomi.presentation.core.components.glass.LocalGlassScene
import tachiyomi.presentation.core.components.glass.LocalGlassSceneMotion
import tachiyomi.presentation.core.components.glass.LocalGlassTheme
import tachiyomi.presentation.core.components.glass.LocalLightMode
import tachiyomi.presentation.core.util.collectAsState

@Composable
fun TachiyomiTheme(
    appTheme: AppTheme? = null,
    amoled: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val uiPreferences = remember { context.appGraph.uiPreferences }
    val isLight by uiPreferences.lightMode.collectAsState()
    val isMoving by uiPreferences.themeSceneMotion.collectAsState()
    val isBlurred by uiPreferences.themeBlur.collectAsState()
    BaseTachiyomiTheme(
        appTheme = appTheme ?: uiPreferences.appTheme.get(),
        isAmoled = amoled ?: uiPreferences.themeDarkAmoled.get(),
        isMoving = isMoving && !isLight,
        isBlurred = isBlurred && !isLight,
        isLight = isLight,
        content = content,
    )
}

@Composable
fun TachiyomiPreviewTheme(
    appTheme: AppTheme = AppTheme.KACA_MALAM,
    isAmoled: Boolean = false,
    content: @Composable () -> Unit,
) = BaseTachiyomiTheme(appTheme, isAmoled, isMoving = false, isBlurred = true, isLight = false, content)

@Composable
private fun BaseTachiyomiTheme(
    appTheme: AppTheme,
    isAmoled: Boolean,
    isMoving: Boolean,
    isBlurred: Boolean,
    isLight: Boolean,
    content: @Composable () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    MaterialExpressiveTheme(
        colorScheme = remember(appTheme, isDark, isAmoled) {
            getThemeColorScheme(
                appTheme = appTheme,
                isDark = isDark,
                isAmoled = isAmoled,
            )
        },
        shapes = GlassShapes,
    ) {
        CompositionLocalProvider(
            LocalGlassTheme provides true,
            LocalGlassScene provides appTheme.scene,
            LocalGlassSceneMotion provides isMoving,
            LocalGlassBlur provides isBlurred,
            LocalLightMode provides isLight,
            content = content,
        )
    }
}

private val GlassShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

private fun getThemeColorScheme(
    appTheme: AppTheme,
    isDark: Boolean,
    isAmoled: Boolean,
): ColorScheme {
    return colorSchemes.getValue(appTheme).getColorScheme(
        isDark = isDark,
        isAmoled = isAmoled,
        overrideDarkSurfaceContainers = true,
    )
}

private val colorSchemes: Map<AppTheme, BaseColorScheme> = mapOf(
    AppTheme.KACA_MALAM to KacaMalamColorScheme,
    AppTheme.HALLOWEEN to HalloweenColorScheme,
    AppTheme.SNOW to SnowColorScheme,
    AppTheme.OCEAN to OceanColorScheme,
    AppTheme.SAKURA to SakuraColorScheme,
    AppTheme.AURORA to AuroraColorScheme,
    AppTheme.SUNSET to SunsetColorScheme,
    AppTheme.GALAXY to GalaxyColorScheme,
    AppTheme.FOREST to ForestColorScheme,
    AppTheme.CHRISTMAS to ChristmasColorScheme,
    AppTheme.LAVA to LavaColorScheme,
    AppTheme.COFFEE to CoffeeColorScheme,
)
