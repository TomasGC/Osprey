package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.assertTrue

/**
 * Runs [test] with the screen turned to landscape, where the navigation bar can sit at the side; the screen's own
 * rotation comes back afterwards, even when [test] fails.
 */
fun inLandscape(test: () -> Unit) {
    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    device.setOrientationLandscape()
    try {
        test()
    } finally {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }
}

/** The test's window drawn behind the system bars, as the app's is (#176); call before setting the content. */
fun AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>.drawBehindSystemBars() {
    activityRule.scenario.onActivity { it.enableEdgeToEdge() }
}

/**
 * Fails unless [top] starts below the status bar, [bottom] ends above the navigation bar, and both keep clear of a
 * navigation bar at the side (landscape).
 */
fun AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>.assertClearOfSystemBars(
    top: SemanticsNodeInteraction,
    bottom: SemanticsNodeInteraction,
) {
    waitForIdle()
    lateinit var bars: Insets
    activityRule.scenario.onActivity { activity ->
        bars = ViewCompat.getRootWindowInsets(activity.window.decorView)!!
            .getInsets(WindowInsetsCompat.Type.systemBars())
    }
    assertTrue("the window is not drawn behind the status bar", bars.top > 0)
    val pixels = density.density
    val screen = onRoot().getUnclippedBoundsInRoot()
    for (node in listOf(top, bottom)) {
        val bounds = node.getUnclippedBoundsInRoot()
        assertTrue("something is under a navigation bar at the left", bounds.left.value * pixels >= bars.left)
        assertTrue(
            "something is under a navigation bar at the right",
            (screen.right - bounds.right).value * pixels >= bars.right,
        )
    }
    val roomAbove = top.getUnclippedBoundsInRoot().top.value * pixels
    val roomBelow = (screen.bottom - bottom.getUnclippedBoundsInRoot().bottom).value * pixels
    assertTrue("the top is under the status bar", roomAbove >= bars.top)
    assertTrue("the bottom is under the navigation bar", roomBelow >= bars.bottom)
}
