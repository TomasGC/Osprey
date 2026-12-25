package app.osprey.android.ui

import android.content.res.Configuration
import android.graphics.Color
import android.util.TypedValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.MainActivity
import app.osprey.OspreyApplication
import app.osprey.navigation.MENU_LABEL
import app.osprey.settings.ThemeChoice
import app.osprey.theme.OspreyColorSchemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val DARK_LUMINANCE = 0.2f

/** Pixels in from the screen's edge: inside each system bar, clear of its icons. */
private const val EDGE = 2

/** How long the system bars may take to reach their colours after the app starts. */
private const val BARS_SETTLE_MS = 5_000L

/** The real activity with its manifest theme: one title bar, the app's own, and system bars in its colours (#176). */
@RunWith(AndroidJUnit4::class)
class SystemBarsInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun theWindowHasNoActionBarOfItsOwn() {
        assertNull("the theme gives the window an action bar above the app's", composeRule.activity.actionBar)
    }

    private fun systemIsDark(): Boolean = (
        composeRule.activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        ) == Configuration.UI_MODE_NIGHT_YES

    @Test
    fun theWindowBehindTheAppFollowsTheSystemModeBeforeItsFirstFrame() {
        val background = TypedValue()
        composeRule.activity.theme.resolveAttribute(android.R.attr.colorBackground, background, true)
        val isDark = Color.luminance(background.data) < DARK_LUMINANCE
        assertEquals("the window's background does not match the system mode", systemIsDark(), isDark)
    }

    // Read from the screen itself, where One UI's own light bar showed: the window's settings did not say it. One UI
    // fades the status bar in from the previous app's colour, so the bars are read until they settle.
    @Test
    fun bothSystemBarsShowTheAppsBackground() {
        val expected = List(2) { OspreyColorSchemes.systemBarColor(dark = systemIsDark()) }
        var bars = systemBarPixels()
        runCatching { composeRule.waitUntil(BARS_SETTLE_MS) { systemBarPixels().also { bars = it } == expected } }

        assertEquals("status bar, navigation bar", expected, bars)
    }

    // The chosen theme wins over the device's: the bars are painted for the opposite of what the device shows.
    @Test
    fun bothSystemBarsFollowTheChosenThemeNotTheDevicesOne() {
        val settings = (composeRule.activity.application as OspreyApplication).appState.settingsState
        val choice = if (systemIsDark()) ThemeChoice.LIGHT else ThemeChoice.DARK
        val expected = List(2) { OspreyColorSchemes.systemBarColor(dark = choice == ThemeChoice.DARK) }
        try {
            composeRule.runOnUiThread { settings.setTheme(choice) }
            var bars = systemBarPixels()
            runCatching { composeRule.waitUntil(BARS_SETTLE_MS) { systemBarPixels().also { bars = it } == expected } }

            assertEquals("status bar, navigation bar", expected, bars)
        } finally {
            composeRule.runOnUiThread { settings.setTheme(ThemeChoice.SYSTEM) }
        }
    }

    private fun systemBarPixels(): List<Int> {
        val screen = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        return listOf(screen.getPixel(EDGE, EDGE), screen.getPixel(EDGE, screen.height - 1 - EDGE))
    }

    @Test
    fun theAppDrawsItsTitleBarOnceWithTheMenuButton() {
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription(MENU_LABEL).assertCountEquals(1)
    }
}
