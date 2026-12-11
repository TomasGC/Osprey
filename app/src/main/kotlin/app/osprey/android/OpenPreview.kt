package app.osprey.android

import app.osprey.filesystem.FileHandle

/** The file a screen shows large, with the tick that screen keeps for it. */
class OpenPreview(
    val handle: FileHandle,
    val name: String,
    val checkLabel: String,
    val isChecked: () -> Boolean,
    val setChecked: (Boolean) -> Unit,
)
