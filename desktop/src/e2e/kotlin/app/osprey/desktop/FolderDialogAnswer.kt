package app.osprey.desktop

import java.awt.Component
import java.awt.Container
import java.awt.Window
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.swing.JDialog
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

private const val DIALOG_WAIT_MS = 10_000L
private const val POLL_MS = 50L

/**
 * Answers the next real folder dialog the app opens, the way its buttons would: [folder] is chosen and approved, or
 * the dialog is cancelled when it is null. Started before the click that opens the dialog, since that click blocks
 * until the dialog is closed. When no folder dialog shows within [waitMs], every dialog still open is closed, so the
 * click returns and [title] fails, instead of the test hanging on a dialog nobody answers.
 */
class FolderDialogAnswer(private val folder: Path?, private val waitMs: Long = DIALOG_WAIT_MS) {

    private val title = CompletableFuture<String>()

    init {
        thread(isDaemon = true, name = "folder-dialog-answer") { watch() }
    }

    /** The title of the dialog that was answered; fails when none showed. */
    fun title(): String = title.get(waitMs + DIALOG_WAIT_MS, TimeUnit.MILLISECONDS)

    private fun watch() {
        val deadline = System.currentTimeMillis() + waitMs
        while (System.currentTimeMillis() < deadline) {
            val dialog = Window.getWindows().filterIsInstance<JDialog>().firstOrNull { it.isShowing }
            val chooser = dialog?.let { chooserIn(it.contentPane) }
            if (chooser != null) {
                answer(dialog.title, chooser)
                return
            }
            Thread.sleep(POLL_MS)
        }
        SwingUtilities.invokeLater { Window.getWindows().filterIsInstance<JDialog>().forEach(JDialog::dispose) }
        title.completeExceptionally(IllegalStateException("no folder dialog showed within $waitMs ms"))
    }

    private fun answer(shownTitle: String, chooser: JFileChooser) = SwingUtilities.invokeLater {
        if (folder == null) {
            chooser.cancelSelection()
        } else {
            chooser.selectedFile = folder.toFile()
            chooser.approveSelection()
        }
        title.complete(shownTitle)
    }

    private fun chooserIn(component: Component): JFileChooser? = when (component) {
        is JFileChooser -> component
        is Container -> component.components.firstNotNullOfOrNull(::chooserIn)
        else -> null
    }
}
