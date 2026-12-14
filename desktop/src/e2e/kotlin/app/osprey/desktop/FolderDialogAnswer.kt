package app.osprey.desktop

import java.awt.Window
import java.nio.file.Paths
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.swing.JDialog
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

private const val DIALOG_WAIT_MS = 10_000L
private const val SCRIPT = "/answer-folder-dialog.ps1"

/**
 * Answers the next system folder dialog the app opens (#188), the way a user would. Java cannot see inside that
 * window, so a PowerShell script finds it, types in it and presses its buttons: Windows only. Started before the click
 * that opens the dialog, since that click blocks until the dialog is closed. When no folder dialog shows within
 * [waitMs], or it does not accept the answer, every dialog is closed and [title] fails, instead of the test hanging.
 */
class FolderDialogAnswer(private val choice: DialogChoice, private val waitMs: Long = DIALOG_WAIT_MS) {

    private val title = CompletableFuture<String>()

    init {
        thread(isDaemon = true, name = "folder-dialog-answer") { answer() }
    }

    /** The title of the dialog that was answered; fails when none was. */
    fun title(): String = title.get(waitMs + DIALOG_WAIT_MS * 2, TimeUnit.MILLISECONDS)

    private fun answer() {
        val process = ProcessBuilder(command()).redirectErrorStream(true).start()
        val output = process.inputStream.readBytes().toString(Charsets.UTF_8).trim()
        if (process.waitFor() == 0) {
            title.complete(output)
        } else {
            SwingUtilities.invokeLater { Window.getWindows().filterIsInstance<JDialog>().forEach(JDialog::dispose) }
            title.completeExceptionally(IllegalStateException(output))
        }
    }

    private fun command(): List<String> {
        val script = Paths.get(checkNotNull(javaClass.getResource(SCRIPT)).toURI())
        val folder = (choice as? DialogChoice.Choose)?.folder
        return listOf(
            "powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script.toString(),
            "-OwnerId", ProcessHandle.current().pid().toString(),
            "-Action", if (folder == null) "cancel" else "choose",
            "-Folder", folder?.toString().orEmpty(),
            "-WaitMs", waitMs.toString(),
        )
    }
}
