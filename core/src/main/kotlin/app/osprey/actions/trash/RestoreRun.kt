package app.osprey.actions.trash

import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.text.Message

private const val NOT_IN_TRASH = "not in the Trash any more"
private val REPLACED = Message.of("trash.replaced")
private val KEPT_LIBRARY = Message.of("trash.keptLibrary")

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

    /** Settles [conflict] as [choice] and says what that did. */
    fun settle(conflict: RestoreConflict, choice: ConflictChoice): Message = when (choice) {
        ConflictChoice.LIBRARY_COPY -> KEPT_LIBRARY
        ConflictChoice.BOTH -> Message.of("trash.restoredAs", keepBoth(conflict.entry))
        ConflictChoice.TRASH_COPY -> {
            keepTrashCopy(conflict)
            REPLACED
        }
    }

    /** Moves the Trash's file into its year under the first name free there, and returns that name. */
    private fun keepBoth(entry: TrashEntry): String {
        val file = find(entry)
        return intoYear(entry.year) {
            library.place(entry.year, entry.name) { folder, free -> free.also { fs.move(file, folder, it) } }
        }
    }

    /** Moves the library's file into `Replaced`, then the Trash's file into its place; undoes the first on failure. */
    private fun keepTrashCopy(conflict: RestoreConflict) {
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
    private fun <T> intoYear(year: String, action: (FileHandle) -> T): T {
        val folder = yearFolder(year)
        return runCatching { action(folder) }.onFailure { yearFolders.remove(year) }.getOrThrow()
    }
}
