package eu.kanade.presentation.theme.colorscheme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Colors for Kaca malam: deep night blue with translucent panels.
 */
internal object KacaMalamColorScheme : BaseColorScheme() {

    override val darkScheme = darkColorScheme(
        primary = Color(0xFF8FB2FF),
        onPrimary = Color(0xFF0A1A40),
        primaryContainer = Color(0xFF24407F),
        onPrimaryContainer = Color(0xFFD9E4FF),
        secondary = Color(0xFF7FDDF5),
        onSecondary = Color(0xFF04303A),
        secondaryContainer = Color(0xFF1D3A6B),
        onSecondaryContainer = Color(0xFFD2EDFF),
        tertiary = Color(0xFFB7A6FF),
        onTertiary = Color(0xFF1E1245),
        tertiaryContainer = Color(0xFF3A2F73),
        onTertiaryContainer = Color(0xFFE6DFFF),
        error = Color(0xFFFF8A93),
        onError = Color(0xFF3F0A12),
        errorContainer = Color(0xFF7A2433),
        onErrorContainer = Color(0xFFFFDADD),
        background = Color(0xFF0A1230),
        onBackground = Color(0xFFE8EEFF),
        surface = Color(0xFF0A1230),
        onSurface = Color(0xFFE8EEFF),
        surfaceVariant = Color(0xFF1C2A55),
        onSurfaceVariant = Color(0xFFB4C2E8),
        outline = Color(0xFF7C8CBC),
        outlineVariant = Color(0xFF2B3A69),
        scrim = Color(0xFF000000),
        inverseSurface = Color(0xFFE1E8FF),
        inverseOnSurface = Color(0xFF131D42),
        inversePrimary = Color(0xFF2F5BD0),
        surfaceContainerLowest = Color(0xFF070D24),
        surfaceDim = Color(0xFF0A1230),
        surfaceContainerLow = Color(0xFF101A3E),
        surfaceContainer = Color(0xFF14204A),
        surfaceContainerHigh = Color(0xFF1A2857),
        surfaceContainerHighest = Color(0xFF223264),
        surfaceBright = Color(0xFF2A3B72),
        surfaceTint = Color(0xFF8FB2FF),
    )

    override val lightScheme = lightColorScheme(
        primary = Color(0xFF2F5BD0),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD3DFFF),
        onPrimaryContainer = Color(0xFF0B2566),
        secondary = Color(0xFF0B7391),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFCFE3FF),
        onSecondaryContainer = Color(0xFF08344A),
        tertiary = Color(0xFF6A4FD0),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFE4DCFF),
        onTertiaryContainer = Color(0xFF2A1670),
        error = Color(0xFFBF2F42),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDADD),
        onErrorContainer = Color(0xFF5C0F1C),
        background = Color(0xFFEDF3FF),
        onBackground = Color(0xFF111C3D),
        surface = Color(0xFFEDF3FF),
        onSurface = Color(0xFF111C3D),
        surfaceVariant = Color(0xFFD8E2F9),
        onSurfaceVariant = Color(0xFF445276),
        outline = Color(0xFF6F7EA6),
        outlineVariant = Color(0xFFBFCBE8),
        scrim = Color(0xFF000000),
        inverseSurface = Color(0xFF26335C),
        inverseOnSurface = Color(0xFFEDF2FF),
        inversePrimary = Color(0xFF8FB2FF),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFCFDAF2),
        surfaceContainerLow = Color(0xFFE5EDFD),
        surfaceContainer = Color(0xFFDEE8FB),
        surfaceContainerHigh = Color(0xFFD6E1F8),
        surfaceContainerHighest = Color(0xFFCDDAF4),
        surfaceBright = Color(0xFFF6F9FF),
        surfaceTint = Color(0xFF2F5BD0),
    )
}
