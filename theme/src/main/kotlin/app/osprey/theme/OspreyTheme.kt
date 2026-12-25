package app.osprey.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import app.osprey.settings.ThemeChoice

private val LocalOspreyExtraColors = staticCompositionLocalOf { OspreyExtraColors.dark }

/** The Osprey-only colours of the current mode, next to `MaterialTheme.colorScheme`. */
val extraColors: OspreyExtraColors
    @Composable
    @ReadOnlyComposable
    get() = LocalOspreyExtraColors.current

/** Both apps' theme as the user chose it in Settings: the device's own setting, or light or dark fixed. */
@Composable
fun OspreyTheme(choice: ThemeChoice, content: @Composable () -> Unit) =
    OspreyTheme(dark = choice.isDark(isSystemInDarkTheme()), content = content)

/** Both apps' theme: light or dark, following the system unless a mode is given. */
@Composable
fun OspreyTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalOspreyExtraColors provides if (dark) OspreyExtraColors.dark else OspreyExtraColors.light,
    ) {
        MaterialTheme(
            colorScheme = if (dark) OspreyColorSchemes.dark else OspreyColorSchemes.light,
            shapes = OspreyShapes.scale,
            typography = OspreyTypography.scale,
            content = content,
        )
    }
}
