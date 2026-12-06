package app.osprey.desktop

import app.osprey.desktop.testing.TimedTest
import java.awt.GraphicsEnvironment
import java.util.concurrent.ExecutionException
import javax.swing.JDialog
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test

private const val SHORT_WAIT_MS = 300L

/** The helper that answers the real folder dialog must not leave a test hanging when the dialog is not one (#172). */
class FolderDialogAnswerTest : TimedTest() {

    @Before
    fun setUp() = assumeFalse("a dialog needs a screen", GraphicsEnvironment.isHeadless())

    @Test
    fun `a dialog that is no folder dialog is closed and the answer fails`() {
        val answer = FolderDialogAnswer(folder = null, waitMs = SHORT_WAIT_MS)
        val dialog = JDialog(null as java.awt.Frame?, "not a folder dialog", true)

        dialog.isVisible = true // blocks until the helper closes it

        assertTrue(!dialog.isShowing)
        try {
            answer.title()
            fail("no folder dialog showed, the answer must fail")
        } catch (expected: ExecutionException) {
            assertTrue(expected.cause is IllegalStateException)
        }
    }
}
