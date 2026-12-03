package app.osprey.actions.trash

import app.osprey.filesystem.FileAlreadyExistsException
import app.osprey.filesystem.FileHandle

/**
 * The folders a run puts files in, each opened and read once (#163). Another app may write to them meanwhile: a move or
 * a copy refuses a taken name, so the folder is then read again and the file tried once more. Any other failure only
 * forgets the folder, so the next file looks again.
 */
internal class NamedFolders(private val open: (String) -> NamedFolder) {

    private val known = mutableMapOf<String, NamedFolder>()

    /** Calls [put] with the folder of [key] and the first free name for [name]; returns what [put] returns. */
    fun <T> place(key: String, name: String, put: (FileHandle, String) -> T): T = try {
        attempt(key, name, put)
    } catch (_: FileAlreadyExistsException) {
        attempt(key, name, put)
    }

    private fun <T> attempt(key: String, name: String, put: (FileHandle, String) -> T): T {
        val folder = known.getOrPut(key) { open(key) }
        val free = freeTrashName(name, folder.names)
        val placed = runCatching { put(folder.handle, free) }.onFailure { known.remove(key) }.getOrThrow()
        folder.names += free
        return placed
    }
}
