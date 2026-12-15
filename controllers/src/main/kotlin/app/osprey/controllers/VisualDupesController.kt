package app.osprey.controllers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.osprey.actions.trash.TrashLocation
import app.osprey.actions.visual.MoveDupsResult
import app.osprey.actions.visual.VisualDupePlanner
import app.osprey.actions.visual.moveUncheckedToTrash
import app.osprey.actions.visual.retryVisualDupes
import app.osprey.actions.visual.scanOutcome
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.history.RetryPlanner
import app.osprey.history.RunOrigin
import app.osprey.history.RunRecord
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobQueue
import app.osprey.jobs.scopedName
import app.osprey.jobs.underFolder
import app.osprey.jobs.withStoppedNote
import app.osprey.media.MediaMetadataReader

private const val KIND = "visual-dupes"

/**
 * Visual Dupes: the scan, and "move unchecked" for one group, both as jobs of [jobs]. The groups stay in the
 * controller, so switching screens does not lose a scan that took minutes. They belong to the folder they were
 * scanned in: [groupsIn] hands them out for that folder only, so a card can never move files of another year.
 */
@Suppress("LongParameterList") // Each is a part the application hands in; a holder would only rename them.
class VisualDupesController(
    private val fs: FileSystemRepository,
    private val mediaMetadataReader: MediaMetadataReader,
    private val jobs: JobQueue,
    private val library: () -> String = { "" },
    private val savedSize: (FileHandle) -> Long? = { null },
    /** How many photos the scan decodes at a time: the desktop uses its cores, Android decodes one at a time. */
    val scanWorkers: Int = 1,
    private val trashLocation: () -> TrashLocation,
) {
    private var scannedDir by mutableStateOf<FileHandle?>(null)
    private var groups by mutableStateOf(emptyList<VisualDupeGroupUi>())
    private var scannedScope: String? = null

    var scanning by mutableStateOf(false)
        private set

    /** The groups found in [yearDir] by the last scan, or none when that scan was of another folder. */
    fun groupsIn(yearDir: FileHandle): List<VisualDupeGroupUi> = if (scannedDir == yearDir) groups else emptyList()

    fun onScan(yearDir: FileHandle, scope: String? = null) {
        if (scanning) return
        scanning = true
        val label = scopedName("Visual Dupes", scope)
        jobs.enqueue("$label scan", onDone = { scanning = false }, writes = false) { control ->
            val plan = VisualDupePlanner(fs, mediaMetadataReader, scanWorkers).plan(yearDir, control = control)
            if (control.shouldStop()) {
                JobOutcome("$label scan: stopped", stopped = true)
            } else {
                groups = toUiGroups(plan.groups)
                scannedDir = yearDir
                scannedScope = scope
                control.underFolder(scope).scanOutcome("$label scan", plan, mediaMetadataReader::missingTool)
            }
        }
    }

    /** Moves the members of [group] that are not ticked to the Trash, once at least one but not all are ticked. */
    fun moveUnchecked(yearDir: FileHandle, group: VisualDupeGroupUi) {
        val kept = group.members.filter { group.keep[it.name] == true }.map { it.name }.toSet()
        when {
            group.moving || group.done -> Unit
            kept.isEmpty() -> group.status = "Keep at least one image."
            kept.size == group.members.size -> group.status = "Nothing unchecked -- nothing to move."
            else -> {
                group.moving = true
                val trash = trashLocation()
                val label = scopedName("Visual Dupes", scannedScope)
                jobs.enqueue(
                    "$label group #${group.index}",
                    onDone = { group.moving = false },
                    origin = RunOrigin(KIND, library(), scannedScope),
                ) { control ->
                    val placed = control.underFolder(scannedScope)
                    val result = moveUncheckedToTrash(fs, trash, yearDir, group.members, kept, placed, savedSize)
                    val stopped = control.shouldStop()
                    group.done = !stopped && result.failed.isEmpty()
                    group.status = moveStatus(result, stopped)
                    val failures = result.failed.size
                    val counts = "$label group #${group.index}: moved ${result.moved.size}"
                    val summary = if (failures > 0) "$counts, $failures failed" else counts
                    JobOutcome(withStoppedNote(summary, stopped), stopped = stopped, failures = failures)
                }
            }
        }
    }

    /** Retries the files [run] failed on (#83): moves the ones still in [yearDir] to the Trash, with no new scan. */
    fun onRetry(yearDir: FileHandle, run: RunRecord, scope: String? = null) {
        if (run.origin?.kind != KIND || !RetryPlanner.canRetry(run, library(), scope)) return
        val label = scopedName("Visual Dupes", scope)
        val trash = trashLocation()
        jobs.enqueue("$label retry", origin = RetryPlanner.retryOrigin(run)) { control ->
            val failed = RetryPlanner.failedNames(run)
            val sizes = RetryPlanner.failedSizes(run)
            val result = retryVisualDupes(fs, trash, yearDir, failed, control.underFolder(scope), sizes, savedSize)
            val stopped = control.shouldStop()
            val failures = result.failed.size
            val counts = "$label retry: moved ${result.moved.size}"
            val summary = if (failures > 0) "$counts, $failures failed" else counts
            JobOutcome(
                RetryPlanner.retrySummary(run, withStoppedNote(summary, stopped)),
                stopped = stopped,
                failures = failures,
            )
        }
    }

    private fun moveStatus(result: MoveDupsResult, stopped: Boolean): String {
        val failed = result.failed.takeIf { it.isNotEmpty() }?.let { ", failed ${it.size} (${it.joinToString(", ")})" }
        val skipped = result.skipped.takeIf { it.isNotEmpty() }?.let { " (skipped: ${it.joinToString(", ")})" }
        return (if (stopped) "Stopped after moving " else "Moved ") + result.moved.size + failed.orEmpty() +
            skipped.orEmpty()
    }
}
