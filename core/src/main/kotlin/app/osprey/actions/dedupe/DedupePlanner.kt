package app.osprey.actions.dedupe

import app.osprey.actions.trash.TrashAction
import app.osprey.actions.trash.TrashFolders
import app.osprey.actions.trash.TrashLocation
import app.osprey.actions.trash.freeTrashName
import app.osprey.filesystem.FileEntry
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.filesystem.failureReason
import app.osprey.jobs.JobControl
import app.osprey.jobs.NoJobControl
import app.osprey.jobs.forEachUntilStopped
import app.osprey.jobs.tryFile
import app.osprey.text.Message

/**
 * Finds byte-identical duplicates among the files directly inside `root` and plans moving all
 * but one of each group into the year's Dedupe trash (`Trash/<year>/Dedupe`). A re-platform of the
 * POC's `plan_dedupe`/`apply_dedupe`/`describe_dedupe`: group by size first (cheap), then by content
 * hash only within same-size groups (expensive) — a real performance decision worth preserving,
 * not an accident of the Python implementation.
 */
class DedupePlanner(private val fs: FileSystemRepository) {

    private val trashFolders = TrashFolders(fs)

    /**
     * Scans `root`'s immediate files — subfolders are never touched, since they simply aren't
     * files. Within each duplicate group, the file with the shortest name wins (ties broken
     * alphabetically, case-insensitive); every other file in the group is queued to move into
     * [trash]'s Dedupe folder, suffixed with `__dupN` if its name is already taken there. Nothing
     * on disk changes — call [apply] to act on the result. A file that cannot be read to be compared is listed in
     * [DedupePlan.unreadable] and left out of every group, so it is never moved nor kept in place of another (#195).
     */
    fun plan(root: FileHandle, trash: TrashLocation, control: JobControl = NoJobControl): DedupePlan {
        val entries = fs.list(root).filterNot { it.isDirectory }
        val taken = trashFolders.existingNames(trash, TrashAction.DEDUPE).toMutableSet()
        val moves = mutableListOf<DedupeMove>()

        val sizeGroups = entries.groupBy { it.sizeBytes }.values.filter { it.size >= 2 }
        val hashes = mutableMapOf<FileHandle, String>()
        val unreadable = mutableListOf<String>()
        val read = control.forEachUntilStopped(sizeGroups.flatten(), FileEntry::name) {
            val failure = failureReason { hashes[it.handle] = fs.contentHash(it.handle) }
            if (failure != null) unreadable += it.name
        }
        if (!read) return DedupePlan(emptyList())

        for (sizeGroup in sizeGroups) {
            for (hashGroup in sizeGroup.filter { it.handle in hashes }.groupBy { hashes.getValue(it.handle) }.values) {
                if (hashGroup.size < 2) continue
                val sorted = hashGroup.sortedWith(compareBy({ it.name.length }, { it.name.lowercase() }))
                val keep = sorted.first()
                for (extra in sorted.drop(1)) {
                    val destName = freeTrashName(extra.name, taken)
                    taken += destName
                    moves += DedupeMove(extra.handle, extra.name, destName, keep.name)
                }
            }
        }
        return DedupePlan(moves, unreadable.sorted())
    }

    /**
     * Logs one `TRASH <name>  (dup of <keep>)` line per move, then one `UNREADABLE <name>` line per file that could
     * not be read. Returns the move count.
     */
    fun describe(plan: DedupePlan, log: (Message) -> Unit): Int {
        for (move in plan.moves) {
            log(Message.of("line.trash", move.sourceName, move.keepName))
        }
        plan.unreadable.forEach { log(Message.of("line.unreadable", it)) }
        return plan.moves.size
    }

    /**
     * Moves every extra file in [plan] into [trash]'s Dedupe folder, creating it only if [plan]
     * actually has moves — a no-op run never creates clutter.
     * Returns how many files it moved; [control] can stop it between two files.
     */
    fun apply(plan: DedupePlan, trash: TrashLocation, control: JobControl = NoJobControl): Int {
        if (plan.moves.isEmpty()) return 0
        val destination = trashFolders.ensure(trash, TrashAction.DEDUPE)
        var moved = 0
        control.forEachUntilStopped(plan.moves, DedupeMove::sourceName) { move ->
            val where = "${TrashAction.DEDUPE.folderName}/${move.destName}"
            val worked = control.tryFile(
                move.sourceName,
                Message.of("dedupe.moved", trash.year, where, move.keepName),
            ) {
                fs.move(move.source, destination, move.destName)
            }
            if (worked) moved++
        }
        return moved
    }
}
