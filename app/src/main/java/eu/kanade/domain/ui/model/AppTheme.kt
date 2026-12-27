package eu.kanade.domain.ui.model

import dev.icerock.moko.resources.StringResource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.glass.GlassScene

enum class AppTheme(val titleRes: StringResource, val scene: GlassScene) {
    KACA_MALAM(MR.strings.theme_kacamalam, GlassScene.NIGHT),
    HALLOWEEN(MR.strings.theme_halloween, GlassScene.HALLOWEEN),
    SNOW(MR.strings.theme_snow, GlassScene.SNOW),
    OCEAN(MR.strings.theme_ocean, GlassScene.OCEAN),
    SAKURA(MR.strings.theme_sakura, GlassScene.SAKURA),
    AURORA(MR.strings.theme_aurora, GlassScene.AURORA),
    SUNSET(MR.strings.theme_sunset, GlassScene.SUNSET),
    GALAXY(MR.strings.theme_galaxy, GlassScene.GALAXY),
    FOREST(MR.strings.theme_forest, GlassScene.FOREST),
    CHRISTMAS(MR.strings.theme_christmas, GlassScene.CHRISTMAS),
    LAVA(MR.strings.theme_lava, GlassScene.LAVA),
    COFFEE(MR.strings.theme_coffee, GlassScene.COFFEE),
}
