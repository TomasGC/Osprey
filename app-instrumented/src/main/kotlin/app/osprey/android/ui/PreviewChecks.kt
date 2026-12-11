package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.rules.ActivityScenarioRule
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobQueue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

private typealias ActivityComposeRule =
    AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>

/** Of the screen's height in landscape, what the photo must at least get (#181). */
private const val LANDSCAPE_SHARE = 0.85f

/** In portrait the controls stay below the photo, which keeps at least this share. */
private const val PORTRAIT_SHARE = 0.5f

/** Two finished jobs, so the job strip takes its room under the screen. */
fun addFinishedJobs(jobs: JobQueue) {
    repeat(2) { jobs.enqueue("Job $it", writes = false) { _ -> JobOutcome("done") } }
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

/** Back closes the preview and leaves the app open. */
fun ActivityComposeRule.assertBackClosesThePreview() {
    pressSystemBack()
    onAllNodesWithTag("viewer").assertCountEquals(0)
    activityRule.scenario.onActivity { assertFalse("Back left the app", it.isFinishing) }
}
