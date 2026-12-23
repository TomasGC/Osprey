package app.osprey.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * The type scale of both apps: a 13 sp body, 12 and 11 for what is secondary, 10 for labels over a group, and the
 * three sizes above it. Values: wiki page UI Design, Shape, type, size. Only the roles a screen reads are set; the
 * rest keep Material's, so a Material component that reads another still gets a size.
 */
object OspreyTypography {
    private const val LINE_HEIGHT_FACTOR = 1.4f

    private fun style(base: TextStyle, size: Int, weight: FontWeight? = null): TextStyle = base.copy(
        fontSize = size.sp,
        lineHeight = (size * LINE_HEIGHT_FACTOR).sp,
        fontWeight = weight ?: base.fontWeight,
    )

    val scale: Typography = Typography().let { m ->
        m.copy(
            labelSmall = style(m.labelSmall, size = 10),
            labelMedium = style(m.labelMedium, size = 11),
            labelLarge = style(m.labelLarge, size = 13, weight = FontWeight.Medium),
            bodySmall = style(m.bodySmall, size = 12),
            bodyMedium = style(m.bodyMedium, size = 13),
            bodyLarge = style(m.bodyLarge, size = 13),
            titleMedium = style(m.titleMedium, size = 16, weight = FontWeight.SemiBold),
            headlineSmall = style(m.headlineSmall, size = 18, weight = FontWeight.SemiBold),
            headlineMedium = style(m.headlineMedium, size = 20, weight = FontWeight.SemiBold),
        )
    }
}
