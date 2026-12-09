package app.osprey.android.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.toArgb

/** The app's colours: dark only (see Android platform decisions), shared by the screens and the system bars. */
val ospreyColors: ColorScheme = darkColorScheme()

/** The app's background as a platform colour, for the system bars. */
val ospreyBackground: Int = ospreyColors.surface.toArgb()
