package app.osprey.theme

import androidx.compose.ui.unit.sp
import app.osprey.desktop.testing.TimedTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** The type scale of the wiki page UI Design: body 13, small 12 and 11, title 18, figure 20. */
class ThemeTypographyTest : TimedTest() {

    @Test
    fun `the type scale has the designed sizes`() {
        val t = OspreyTypography.scale
        assertEquals(
            listOf(10.sp, 11.sp, 12.sp, 13.sp, 13.sp, 13.sp, 16.sp, 18.sp, 20.sp),
            listOf(
                t.labelSmall, t.labelMedium, t.bodySmall, t.bodyMedium, t.bodyLarge, t.labelLarge, t.titleMedium,
                t.headlineSmall, t.headlineMedium,
            ).map { it.fontSize },
        )
    }
}
