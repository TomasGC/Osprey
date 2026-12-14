package app.osprey.desktop

import java.nio.file.Path

/** How [FolderDialogAnswer] answers the dialog: type [Choose.folder] and accept it, or cancel. */
sealed interface DialogChoice {
    data class Choose(val folder: Path) : DialogChoice

    data object Cancel : DialogChoice
}
