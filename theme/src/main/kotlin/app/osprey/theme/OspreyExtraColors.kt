@file:Suppress("MagicNumber") // Hex colour literals, not measurements.

package app.osprey.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * The colours Material 3 has no role for, named by what they mean in Osprey.
 *
 * `reversibleAction` is the fill of a button that moves files to the Trash (they can come back); the fill of a
 * button that cannot be undone is the scheme's `error`. `brand` is for graphics only: white text on it is 4.1:1.
 * `media` is the black a photo is shown on, with the text and icons that sit on it, in both modes.
 */
@Immutable
data class OspreyExtraColors(
    val reversibleAction: Color,
    val onReversibleAction: Color,
    val success: Color,
    val onSuccess: Color,
    val brand: Color,
    val burstContainer: Color,
    val burstBorder: Color,
    val burstBadge: Color,
    val onBurstBadge: Color,
    val media: Color,
    val onMedia: Color,
    val mutedOnMedia: Color,
) {
    companion object {
        private val brandBlue = Color(0xFF048B9A)

        // A photo is shown on black in both modes, so what sits on it does not follow the mode.
        private val mediaBlack = Color(0xFF000000)
        private val mediaWhite = Color(0xFFFFFFFF)
        private val mediaMuted = Color(0xFFB8B8B8)

        val dark = OspreyExtraColors(
            reversibleAction = Color(0xFFFFB870),
            onReversibleAction = Color(0xFF3A1F00),
            success = Color(0xFF7FDC9A),
            onSuccess = Color(0xFF003919),
            brand = brandBlue,
            burstContainer = Color(0xFF1C1A14),
            burstBorder = Color(0xFF5A4A12),
            burstBadge = Color(0xFFE8B400),
            onBurstBadge = Color(0xFF1A1500),
            media = mediaBlack,
            onMedia = mediaWhite,
            mutedOnMedia = mediaMuted,
        )

        val light = OspreyExtraColors(
            reversibleAction = Color(0xFF9A4A00),
            onReversibleAction = Color(0xFFFFFFFF),
            success = Color(0xFF1B6B3A),
            onSuccess = Color(0xFFFFFFFF),
            brand = brandBlue,
            burstContainer = Color(0xFFFFF6D6),
            burstBorder = Color(0xFFD9B84A),
            burstBadge = Color(0xFF8A6500),
            onBurstBadge = Color(0xFFFFFFFF),
            media = mediaBlack,
            onMedia = mediaWhite,
            mutedOnMedia = mediaMuted,
        )
    }
}
