package app.osprey.actions.trash

import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository

private const val NOT_IN_TRASH = "not in the Trash any more"

/** What one restore remembers, so that each folder is looked up and read once for all its files (#163). */
internal class RestoreRun(private val fs: FileSystemRepository, private val libraryRoot: FileHandle) {

    val locator = TrashLocator(fs, libraryRoot)

    private val yearFolders = mutableMapOf<String, FileHandle>()

    private val trashFolders = TrashFolders(fs)

    private val replaced = NamedFolders { year ->
        trashFolders.open(TrashLocation(libraryRoot, year), TrashAction.REPLACED)
    }

    private val library = NamedFolders { year -> trashFolders.named(yearFolder(year)) }

    /** Moves the Trash's file into its year as [newName]. */
    fun moveBack(entry: TrashEntry, newName: String) {
        val file = find(entry)
        intoYear(entry.year) { fs.move(file, it, newName) }
    }

    /** Moves the Trash's file into its year under the first name free there. */
    fun keepBoth(entry: TrashEntry) {
        val file = find(entry)
        intoYear(entry.year) {
            library.place(entry.year, entry.name) { folder, free -> fs.move(file, folder, free) }
        }
    }

    /** Moves the library's file into `Replaced`, then the Trash's file into its place; undoes the first on failure. */
    fun keepTrashCopy(conflict: RestoreConflict) {
        val entry = conflict.entry
        val file = find(entry)
        // The library file keeps its own name, which may differ from the Trash file's by case (#132).
        val libraryName = conflict.existing.name
        intoYear(entry.year) { yearFolder ->
            val parked = replaced.place(entry.year, libraryName) { folder, free ->
                fs.move(conflict.existing.handle, folder, free)
            }
            runCatching { fs.move(file, yearFolder) }
                .onFailure { fs.move(parked, yearFolder, libraryName) }
                .getOrThrow()
        }
    }

    private fun find(entry: TrashEntry): FileHandle = checkNotNull(locator.find(entry)) { NOT_IN_TRASH }.handle

    private fun yearFolder(year: String): FileHandle = yearFolders.getOrPut(year) { fs.createFolder(libraryRoot, year) }

    /** Runs [action] on the year's folder, and forgets the folder if it fails: it may be gone. */
    private fun intoYear(year: String, action: (FileHandle) -> Unit) {
        val folder = yearFolder(year)
        runCatching { action(folder) }.onFailure { yearFolders.remove(year) }.getOrThrow()
    }
}
