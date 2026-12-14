package app.osprey.desktop

import app.osprey.desktop.testing.TimedTest
import com.formdev.flatlaf.util.SystemFileChooser
import java.util.concurrent.ExecutionException
import javax.swing.JDialog
import javax.swing.SwingUtilities
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

private const val SHORT_WAIT_MS = 300L
private const val SYSTEM_DIALOG_WAIT_MS = 3_000L

/** The helper that answers the folder dialog must not leave a test hanging when the dialog is not one (#172). */
class FolderDialogAnswerTest : TimedTest() {

    @Before
    fun setUp() =
        assumeTrue("the helper drives Windows dialogs", System.getProperty("os.name").startsWith("Windows"))

    @Test
    fun `a dialog that is no folder dialog is closed and the answer fails`() {
        val answer = FolderDialogAnswer(DialogChoice.Cancel, SHORT_WAIT_MS)
        val dialog = JDialog(null as java.awt.Frame?, "not a folder dialog", true)

        dialog.isVisible = true // blocks until the helper closes it

        assertTrue(!dialog.isShowing)
        assertFails(answer)
    }

    @Test
    fun `a system dialog that asks for a file is closed and the answer fails`() {
        val answer = FolderDialogAnswer(DialogChoice.Cancel, SYSTEM_DIALOG_WAIT_MS)

        SwingUtilities.invokeAndWait { SystemFileChooser().showOpenDialog(null) } // blocks until it is closed

        assertFails(answer)
    }

    private fun assertFails(answer: FolderDialogAnswer) {
        try {
            answer.title()
            fail("no folder dialog showed, the answer must fail")
        } catch (expected: ExecutionException) {
            assertTrue(expected.cause is IllegalStateException)
        }
    }
}
