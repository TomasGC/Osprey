package app.osprey.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import app.osprey.controllers.ProvideTexts
import app.osprey.desktop.AppState
import app.osprey.jobs.closeRisk

/** The app's window. [onReady] gets it once it is set up; only tests use it. */
@Composable
fun ApplicationScope.OspreyWindow(state: AppState, onReady: (ComposeWindow) -> Unit = {}) {
    var asking by remember { mutableStateOf(false) }

    Window(
        // The entries are read here, in the click, not in this scope: reading them would recompose it on every job.
        onCloseRequest = { if (closeRisk(state.jobs.entries.value)) asking = true else exitApplication() },
        state = rememberWindowState(size = DEFAULT_WINDOW_SIZE),
        title = "Osprey",
    ) {
        LaunchedEffect(Unit) {
            window.limitToMinimumSize()
            onReady(window)
        }
        OspreyApp(state)
        TaskbarEffect(state.jobs, window)
        if (asking) {
            ProvideTexts(state.settingsState.language) {
                CloseGuard(state.jobs, onKeep = { asking = false }, onQuit = ::exitApplication)
            }
        }
    }
}
