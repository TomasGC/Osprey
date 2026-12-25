@file:Suppress("MagicNumber") // Hex colour literals, not measurements.

package app.osprey.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * The two Material 3 colour schemes of the app, one per mode. Values: wiki page UI Design, Colours.
 *
 * Every role a Material component can read is set, so none falls back to Material's own purple. A card is
 * `surfaceContainer` and the three containers above it, the page is `background`, the drawer and panels are `surface`.
 */
object OspreyColorSchemes {
    private val darkBackground = Color(0xFF0D1516)
    private val darkSurface = Color(0xFF141E1F)
    private val darkCard = Color(0xFF1D292B)
    private val darkText = Color(0xFFE2E8E9)
    private val darkPrimary = Color(0xFF5AD2E2)
    private val darkOnPrimary = Color(0xFF00262B)
    private val darkSelected = Color(0xFF17494F)
    private val darkOnSelected = Color(0xFFBAF0F7)
    private val darkError = Color(0xFFFFB4AB)
    private val darkOnError = Color(0xFF561E19)

    private val lightBackground = Color(0xFFF4FAFB)
    private val lightSurface = Color(0xFFEBF3F4)
    private val lightCard = Color(0xFFFFFFFF)
    private val lightText = Color(0xFF121A1C)
    private val lightPrimary = Color(0xFF036B78)
    private val lightOnPrimary = Color(0xFFFFFFFF)
    private val lightSelected = Color(0xFFCEEEF3)
    private val lightOnSelected = Color(0xFF02272C)
    private val lightError = Color(0xFFBA1A1A)
    private val lightOnError = Color(0xFFFFFFFF)
    private val lightErrorContainer = Color(0xFFFFDAD6)
    private val lightOnErrorContainer = Color(0xFF410002)

    /** The colour the system bars take in a mode: the app's surface, as a platform colour. */
    fun systemBarColor(dark: Boolean): Int = (if (dark) this.dark else light).surface.toArgb()

    val dark: ColorScheme = darkColorScheme(
        primary = darkPrimary,
        onPrimary = darkOnPrimary,
        primaryContainer = darkSelected,
        onPrimaryContainer = darkOnSelected,
        inversePrimary = lightPrimary,
        secondary = darkPrimary,
        onSecondary = darkOnPrimary,
        secondaryContainer = darkSelected,
        onSecondaryContainer = darkOnSelected,
        tertiary = darkPrimary,
        onTertiary = darkOnPrimary,
        tertiaryContainer = darkSelected,
        onTertiaryContainer = darkOnSelected,
        background = darkBackground,
        onBackground = darkText,
        surface = darkSurface,
        onSurface = darkText,
        surfaceVariant = darkCard,
        onSurfaceVariant = Color(0xFF9EB0B3),
        surfaceTint = darkPrimary,
        inverseSurface = darkText,
        inverseOnSurface = darkBackground,
        error = darkError,
        onError = darkOnError,
        errorContainer = darkOnError,
        onErrorContainer = darkError,
        outline = Color(0xFF3F5255),
        outlineVariant = Color(0xFF2A3A3C),
        scrim = Color.Black,
        surfaceBright = darkCard,
        surfaceDim = darkBackground,
        surfaceContainerLowest = darkBackground,
        surfaceContainerLow = darkSurface,
        surfaceContainer = darkCard,
        surfaceContainerHigh = darkCard,
        surfaceContainerHighest = darkCard,
    )

    val light: ColorScheme = lightColorScheme(
        primary = lightPrimary,
        onPrimary = lightOnPrimary,
        primaryContainer = lightSelected,
        onPrimaryContainer = lightOnSelected,
        inversePrimary = darkPrimary,
        secondary = lightPrimary,
        onSecondary = lightOnPrimary,
        secondaryContainer = lightSelected,
        onSecondaryContainer = lightOnSelected,
        tertiary = lightPrimary,
        onTertiary = lightOnPrimary,
        tertiaryContainer = lightSelected,
        onTertiaryContainer = lightOnSelected,
        background = lightBackground,
        onBackground = lightText,
        surface = lightSurface,
        onSurface = lightText,
        surfaceVariant = lightCard,
        onSurfaceVariant = Color(0xFF516467),
        surfaceTint = lightPrimary,
        inverseSurface = lightText,
        inverseOnSurface = lightBackground,
        error = lightError,
        onError = lightOnError,
        errorContainer = lightErrorContainer,
        onErrorContainer = lightOnErrorContainer,
        outline = Color(0xFF9BB2B5),
        outlineVariant = Color(0xFFD3E1E3),
        scrim = Color.Black,
        surfaceBright = lightCard,
        surfaceDim = lightBackground,
        surfaceContainerLowest = lightBackground,
        surfaceContainerLow = lightSurface,
        surfaceContainer = lightCard,
        surfaceContainerHigh = lightCard,
        surfaceContainerHighest = lightCard,
    )
}
