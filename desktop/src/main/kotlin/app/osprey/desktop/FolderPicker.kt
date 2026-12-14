package app.osprey.desktop

import com.formdev.flatlaf.util.SystemFileChooser
import java.nio.file.Path
import java.util.concurrent.Callable
import java.util.concurrent.FutureTask
import javax.swing.SwingUtilities

/**
 * Asks for a folder in the system's own dialog (#188): Explorer's on Windows, GTK's on Linux, where the path can be
 * read and pasted. Where that dialog is not available (no GTK 3), FlatLaf shows Swing's chooser. Null when cancelled.
 */
fun pickFolder(title: String, startAt: Path?): Path? = onUiThread { showFolderChooser(title, startAt) }

private fun showFolderChooser(title: String, startAt: Path?): Path? {
    val chooser = folderChooser(title, startAt)
    val result = chooser.showOpenDialog(null)
    return if (result == SystemFileChooser.APPROVE_OPTION) chooser.selectedFile.toPath() else null
}

/** The folder dialog, opened at [startAt], or at the system's default when it is null. */
internal fun folderChooser(title: String, startAt: Path?): SystemFileChooser {
    val chooser = SystemFileChooser()
    chooser.dialogTitle = title
    chooser.fileSelectionMode = SystemFileChooser.DIRECTORIES_ONLY
    startAt?.let { chooser.currentDirectory = it.toFile() }
    return chooser
}

/** Runs [block] on Swing's event thread, where FlatLaf requires the dialog to be opened, and returns its result. */
private fun <T> onUiThread(block: () -> T): T {
    if (SwingUtilities.isEventDispatchThread()) return block()
    val task = FutureTask(Callable(block))
    SwingUtilities.invokeAndWait(task)
    return task.get()
}
