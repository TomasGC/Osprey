package app.osprey.actions.trash

import app.osprey.filesystem.FileHandle

/** A folder and the names it holds, as far as the run knows. */
internal class NamedFolder(val handle: FileHandle, val names: MutableSet<String>)
