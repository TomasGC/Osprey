package app.osprey.android

import android.os.Bundle
import android.util.Log
import androidx.test.runner.AndroidJUnitRunner
import app.osprey.android.filesystem.SafGrant
import java.util.Locale

private const val TAG = "OspreyRunner"

/**
 * The test runner: it runs in English whatever the device says. Before the tests and after them, it removes the
 * folder and grant of the picker helper, so a run starts clean even after one that was killed.
 */
class OspreyInstrumentationRunner : AndroidJUnitRunner() {
    override fun onCreate(arguments: Bundle?) {
        // The tests look for English texts: a device set to another language must not change what a first run saves.
        Locale.setDefault(Locale.ENGLISH)
        super.onCreate(arguments)
    }

    override fun onStart() {
        waitForIdleSync() // the app under test is up before its grants are read
        cleanUp()
        super.onStart()
    }

    override fun finish(resultCode: Int, results: Bundle?) {
        cleanUp()
        super.finish(resultCode, results)
    }

    private fun cleanUp() {
        try {
            SafGrant.cleanUp(targetContext)
        } catch (e: SecurityException) {
            // The results are what the run is for: a cleanup that fails is logged and the next picker flow retries it.
            Log.w(TAG, "could not clean up the picker helper's folder and grant", e)
        }
    }
}
