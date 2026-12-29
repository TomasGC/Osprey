package app.osprey.actions.rename

import app.osprey.text.Message
import app.osprey.actions.TakenNames
import app.osprey.actions.splitStemAndSuffix
import app.osprey.filesystem.FileEntry
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.history.stateOf
import app.osprey.jobs.JobControl
import app.osprey.jobs.NoJobControl
import app.osprey.jobs.applyToFile
import app.osprey.jobs.forEachUntilStopped

/**
 * Strips sync/OS duplicate-copy suffixes ("photo (2).jpg", "photo - Copy.jpg", "photo_1.jpg")
 * from every file directly inside `root`. A straight re-platform of the POC's
 * `plan_rename`/`apply_rename`/`describe_rename` against [FileSystemRepository] instead of real
 * paths — the suffix-stripping rules themselves ([cleanStem]) need no repository at all.
 */
class RenamePlanner(private val fs: FileSystemRepository) {

    /**
     * Scans `root`: every file whose [cleanStem]-ed name differs from its current one is queued
     * to rename. A file whose target name already exists, or was already claimed earlier in
     * this same plan, is skipped rather than silently overwritten or crashing. Directories are
     * never considered. Nothing on disk changes — call [apply] to act on the result.
     */
    fun plan(root: FileHandle, control: JobControl = NoJobControl): RenamePlan {
        val entries = fs.list(root).sortedBy { it.name }
        val names = TakenNames(entries.map { it.name })
        val renames = mutableListOf<RenameAction>()
        val skips = mutableListOf<RenameAction>()

        control.forEachUntilStopped(entries.filterNot { it.isDirectory }, FileEntry::name) { entry ->
            candidateRename(entry)?.let { action ->
                if (action.targetName in names) {
                    skips += action
                } else {
                    names.claim(action.targetName)
                    renames += action
                }
            }
        }
        return RenamePlan(renames, skips)
    }

    private fun candidateRename(entry: FileEntry): RenameAction? {
        val (stem, suffix) = splitStemAndSuffix(entry.name)
        val newStem = cleanStem(stem)
        if (newStem == stem) return null
        return RenameAction(entry.handle, entry.name, "$newStem$suffix", entry.sizeBytes)
    }

    /** Logs skips, then renames — one line each. Returns the rename count. */
    fun describe(plan: RenamePlan, log: (Message) -> Unit): Int {
        for (skip in plan.skips) {
            log(Message.of("line.rename.skip", skip.sourceName, skip.targetName))
        }
        for (rename in plan.renames) {
            log(Message.of("line.rename", rename.sourceName, rename.targetName))
        }
        return plan.renames.size
    }

    /**
     * Renames every file in [plan], stopping between two files when [control] says so; returns how many.
     * A file the file system refuses is recorded as failed and the next one is still renamed (#79).
     */
    fun apply(plan: RenamePlan, control: JobControl = NoJobControl): Int {
        var renamed = 0
        control.forEachUntilStopped(plan.renames, RenameAction::sourceName) { rename ->
            val worked = control.applyToFile(rename.sourceName) {
                before = fs.stateOf(rename.source, rename.sourceName, rename.sizeBytes)
                val target = fs.rename(rename.source, rename.targetName)
                after = fs.stateOf(target, rename.targetName, rename.sizeBytes)
            }
            if (worked) renamed++
        }
        return renamed
    }
}
