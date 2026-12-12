package app.osprey.android.ui

import android.content.res.Configuration
import android.graphics.Rect
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.UiDevice
import kotlin.math.roundToInt
import org.junit.Assert.assertTrue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

private const val TURN_MS = 10_000L

/**
 * Runs [test] with the screen turned to landscape, where the navigation bar can sit at the side; the screen's own
 * rotation comes back afterwards, even when [test] fails.
 *
 * The screen turns before Android makes the activity again, so [test] starts only once an activity has resumed in
 * landscape: content set on the one about to be destroyed would be gone (#181).
 */
fun inLandscape(test: () -> Unit) {
    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    val turned = CountDownLatch(1)
    val resumedInLandscape = ActivityLifecycleCallback { activity, stage ->
        val landscape = activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (stage == Stage.RESUMED && landscape) turned.countDown()
    }
    val activities = ActivityLifecycleMonitorRegistry.getInstance()
    activities.addLifecycleCallback(resumedInLandscape)
    try {
        device.setOrientationLandscape()
        assertTrue("no activity resumed in landscape", turned.await(TURN_MS, TimeUnit.MILLISECONDS))
        test()
    } finally {
        activities.removeLifecycleCallback(resumedInLandscape)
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
 * navigation bar at the side (landscape). Measured in screen pixels against the activity's window, so a node shown in
 * a dialog of its own is measured too.
 */
fun AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>.assertClearOfSystemBars(
    top: SemanticsNodeInteraction,
    bottom: SemanticsNodeInteraction,
) {
    waitForIdle()
    lateinit var bars: Insets
    lateinit var window: Rect
    activityRule.scenario.onActivity { activity ->
        val decor = activity.window.decorView
        bars = ViewCompat.getRootWindowInsets(decor)!!.getInsets(WindowInsetsCompat.Type.systemBars())
        val origin = IntArray(2).also(decor::getLocationOnScreen)
        window = Rect(origin[0], origin[1], origin[0] + decor.width, origin[1] + decor.height)
    }
    assertTrue("the window is not drawn behind the status bar", bars.top > 0)
    for (node in listOf(top, bottom)) {
        val bounds = node.onScreen()
        assertTrue("something is under a navigation bar at the left", bounds.left - window.left >= bars.left)
        assertTrue("something is under a navigation bar at the right", window.right - bounds.right >= bars.right)
    }
    assertTrue("the top is under the status bar", top.onScreen().top - window.top >= bars.top)
    assertTrue("the bottom is under the navigation bar", window.bottom - bottom.onScreen().bottom >= bars.bottom)
}

/** Where the node is on the screen, in pixels, unclipped. */
internal fun SemanticsNodeInteraction.onScreen(): Rect {
    val node = fetchSemanticsNode()
    val left = node.positionOnScreen.x.roundToInt()
    val top = node.positionOnScreen.y.roundToInt()
    return Rect(left, top, left + node.size.width, top + node.size.height)
}
