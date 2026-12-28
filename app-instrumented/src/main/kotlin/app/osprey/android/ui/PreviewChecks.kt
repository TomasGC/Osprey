package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobQueue
import app.osprey.text.Message
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

private typealias ActivityComposeRule =
    AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>

/** Of the screen's height in landscape, what the photo must at least get (#181). */
private const val LANDSCAPE_SHARE = 0.85f

/** In portrait the controls stay below the photo, which keeps at least this share. */
private const val PORTRAIT_SHARE = 0.5f

private const val FOCUS_MS = 5_000L

/** Two finished jobs, so the job strip takes its room under the screen. */
fun addFinishedJobs(jobs: JobQueue) {
    repeat(2) { jobs.enqueue(Message.Text("Job $it"), writes = false) { _ -> JobOutcome("done") } }
}

private fun ActivityComposeRule.viewerShare(): Float {
    waitForIdle()
    var height = 0
    activityRule.scenario.onActivity { height = it.window.decorView.height }
    return onNodeWithTag("viewer").onScreen().height().toFloat() / height
}

fun ActivityComposeRule.assertPhotoGetsMostOfTheHeight() {
    val share = viewerShare()
    assertTrue("the photo has $share of the height", share >= LANDSCAPE_SHARE)
}

fun ActivityComposeRule.assertControlsBelowThePhoto() {
    val share = viewerShare()
    assertTrue("the photo has $share of the height", share >= PORTRAIT_SHARE)
    val viewer = onNodeWithTag("viewer").onScreen()
    assertTrue("Close is not below the photo", onNodeWithText("Close").onScreen().top >= viewer.bottom)
}

/** The activity made again, as a rotation does, over the same app state; [content] is what the app would set. */
fun ActivityComposeRule.recreateWith(content: @Composable () -> Unit) {
    activityRule.scenario.recreate()
    activityRule.scenario.onActivity { activity -> activity.setContent { content() } }
    waitForIdle()
}

/** A window of [width] by [height], whatever the screen is, as in split screen. */
@Composable
fun InWindow(width: Dp, height: Dp, content: @Composable () -> Unit) {
    Layout(content) { measurables, _ ->
        val window = Constraints.fixed(width.roundToPx(), height.roundToPx())
        val placed = measurables.map { it.measure(window) }
        layout(window.maxWidth, window.maxHeight) { placed.forEach { it.place(0, 0) } }
    }
}

/** A preview or a review is a window of its own over the app, so it takes the focus: nothing behind it can be used. */
fun ActivityComposeRule.assertNothingBehindKeepsTheFocus() {
    waitUntil(FOCUS_MS) {
        var focused = true
        activityRule.scenario.onActivity { focused = it.window.decorView.hasWindowFocus() }
        !focused
    }
}

/**
 * The device's own Back, which reaches whichever window has the focus, unlike [pressSystemBack], which goes to the
 * activity past any dialog. Waits for [until], what that Back should bring.
 */
fun ActivityComposeRule.pressDeviceBack(until: () -> Boolean) {
    assertNothingBehindKeepsTheFocus()
    device().pressBack()
    waitUntil(FOCUS_MS, until)
}

fun ActivityComposeRule.previewIsClosed() = onAllNodesWithTag("viewer").fetchSemanticsNodes().isEmpty()

fun device(): UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

/** Back closes the preview and leaves the app open. */
fun ActivityComposeRule.assertBackClosesThePreview() {
    pressDeviceBack { previewIsClosed() }
    activityRule.scenario.onActivity { assertFalse("Back left the app", it.isFinishing) }
}
