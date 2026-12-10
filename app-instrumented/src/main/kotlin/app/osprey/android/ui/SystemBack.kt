package app.osprey.android.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule

/** The system's Back, as the activity receives it. */
fun AndroidComposeTestRule<*, out ComponentActivity>.pressSystemBack() {
    runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
    waitForIdle()
}
