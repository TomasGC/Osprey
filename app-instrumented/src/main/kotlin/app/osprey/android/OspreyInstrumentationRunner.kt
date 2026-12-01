package app.osprey.android

import android.os.Bundle
import android.util.Log
import androidx.test.runner.AndroidJUnitRunner
import app.osprey.android.filesystem.SafGrant

private const val TAG = "OspreyRunner"

/**
 * The test runner: before the tests and after them, it removes the folder and grant of the picker helper, so a run
 * starts clean even after one that was killed.
 */
class OspreyInstrumentationRunner : AndroidJUnitRunner() {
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
