package app.osprey.android.ui

import android.graphics.Color
import android.util.TypedValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.osprey.MainActivity
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val MENU_BUTTON = "☰"
private const val DARK_LUMINANCE = 0.2f

/** The real activity with its manifest theme: the screen has one title bar, the app's own (#176). */
@RunWith(AndroidJUnit4::class)
class TitleBarInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun theWindowHasNoActionBarOfItsOwn() {
        assertNull("the theme gives the window an action bar above the app's", composeRule.activity.actionBar)
    }

    @Test
    fun theWindowBehindTheAppIsDarkBeforeItsFirstFrame() {
        val background = TypedValue()
        composeRule.activity.theme.resolveAttribute(android.R.attr.colorBackground, background, true)
        assertTrue(
            "the window shows a light background before the app draws",
            Color.luminance(background.data) < DARK_LUMINANCE,
        )
    }

    @Test
    fun theAppDrawsItsTitleBarOnceWithTheMenuButton() {
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(MENU_BUTTON).assertCountEquals(1)
    }
}
