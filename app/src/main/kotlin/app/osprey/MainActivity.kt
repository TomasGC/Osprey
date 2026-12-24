package app.osprey

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.osprey.android.ui.OspreyApp
import app.osprey.jobs.JobState
import app.osprey.theme.OspreyColorSchemes
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val askForNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private var askedForNotifications = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Both system bars take the app's background in the current mode (#176, #217), drawn behind as Android 15 and
        // later always do. The saved choice is read first, so a chosen theme never opens in the device's colours.
        val app = application as OspreyApplication
        val state = app.appState
        state.settingsState.preloadTheme()
        showBars(state.settingsState.settings.theme.isDark(systemIsDark = deviceIsDark()))
        setContent {
            LaunchedEffect(Unit) { state.start() }
            val dark = state.settingsState.settings.theme.isDark(systemIsDark = isSystemInDarkTheme())
            LaunchedEffect(dark) { showBars(dark) }
            OspreyApp(state)
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.jobs.entries.collect { entries ->
                    if (entries.any { it.state !is JobState.Finished }) askForNotificationsOnce()
                }
            }
        }
    }

    private fun deviceIsDark(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /**
     * Paints both system bars with the app's background in [isDark]'s mode. Left to the theme, One UI painted its own
     * light navigation bar under the dark app. Not `SystemBarStyle.auto`: it leaves the navigation bar's contrast
     * scrim on, which darkens it on Android 10.
     */
    private fun showBars(isDark: Boolean) {
        val bar = OspreyColorSchemes.systemBarColor(isDark)
        val bars = if (isDark) SystemBarStyle.dark(bar) else SystemBarStyle.light(bar, bar)
        enableEdgeToEdge(bars, bars)
    }

    /**
     * Android 13 and later show a job's notification only once the user allowed it. The first job asks, once per
     * run of the app; a refusal does not stop the job, it just runs without a notification.
     */
    private fun askForNotificationsOnce() {
        if (askedForNotifications || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        askedForNotifications = true
        askForNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
