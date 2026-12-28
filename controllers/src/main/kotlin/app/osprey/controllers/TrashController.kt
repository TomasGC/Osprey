package app.osprey.controllers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.osprey.actions.trash.ConflictChoice
import app.osprey.actions.trash.RestoreConflict
import app.osprey.actions.trash.TrashAction
import app.osprey.actions.trash.TrashClearer
import app.osprey.actions.trash.TrashContents
import app.osprey.actions.trash.TrashEntry
import app.osprey.actions.trash.TrashRestorer
import app.osprey.actions.trash.TrashScanner
import app.osprey.actions.trash.TrashSelection
import app.osprey.actions.trash.clearConfirmation
import app.osprey.actions.trash.clearOutcome
import app.osprey.actions.trash.clearResultLines
import app.osprey.actions.trash.restoreOutcome
import app.osprey.actions.trash.resolveOutcome
import app.osprey.actions.trash.resolveResultLines
import app.osprey.actions.trash.restoreResultLines
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.history.RunOrigin
import app.osprey.jobs.JobQueue
import app.osprey.text.Message

/**
 * The Trash screen (#41): what the Trash holds by year and action, the files ticked across its tabs, and
 * the two things that can be done with them. Delete is the only irreversible step in Osprey, so it
 * waits for [confirmation] to be accepted; Restore moves files back and hands the name clashes to
 * [conflicts] for the user to settle. Both, and settling every conflict at once, run as jobs of [jobs]: they report
 * progress per file and can be stopped between two. [onChanged] is called once one is over, so the year list can be
 * read again.
 */
class TrashController(
    private val fs: FileSystemRepository,
    private val jobs: JobQueue,
    private val library: () -> String = { "" },
    private val onChanged: () -> Unit = {},
) {

    val state = ActionUiState()

    var contents by mutableStateOf(TrashContents(emptyList()))
        private set
    var selection by mutableStateOf(TrashSelection())
        private set
    var year by mutableStateOf<String?>(null)
        private set

    /** The open action tab; a tab is chosen by setting it, [selectYear] also picks the year's first action. */
    var action by mutableStateOf<TrashAction?>(null)

    /** The question to answer before deleting, or null when none is pending; set it to null to dismiss. */
    var confirmation by mutableStateOf<Message?>(null)

    private var waiting by mutableStateOf(emptyList<RestoreConflict>())
    private var waitingLibrary by mutableStateOf("")

    /**
     * Restored files whose name is taken in the library, waiting for a choice. None while a Trash job runs, nor once
     * another library than the one they were found in is selected.
     */
    val conflicts: List<RestoreConflict>
        get() = if (state.busy || waitingLibrary != library()) emptyList() else waiting
    var report by mutableStateOf(emptyList<String>())
        private set

    /** The files of the open year and action tab. */
    val currentTab: List<TrashEntry>
        get() {
            val openYear = year ?: return emptyList()
            val openAction = action ?: return emptyList()
            return contents.entries(openYear, openAction)
        }

    val tabFullySelected: Boolean get() = selection.allSelected(currentTab)

    /** Re-reads the Trash of [root]; the selection keeps what is still there and the open tab stays if it can. */
    fun refresh(root: FileHandle) {
        contents = TrashScanner(fs).scan(root)
        selection = selection.retainedIn(contents)
        year = year?.takeIf { it in contents.years } ?: contents.years.firstOrNull()
        val openYear = year
        val actions = if (openYear == null) emptyList() else contents.actions(openYear)
        action = action?.takeIf { it in actions } ?: actions.firstOrNull()
    }

    /**
     * Drops what was shown and ticked for the library being left (#172). Waiting conflicts stay: they are kept for
     * their own library (#167).
     */
    fun forget() {
        contents = TrashContents(emptyList())
        selection = TrashSelection()
        year = null
        action = null
        confirmation = null
        report = emptyList()
    }

    fun selectYear(newYear: String) {
        year = newYear
        action = contents.actions(newYear).firstOrNull()
    }

    fun toggle(entry: TrashEntry) {
        selection = selection.toggle(entry)
    }

    /** Selects every file of the open tab, or unselects them when they all were. */
    fun toggleTab() {
        selection = selection.toggleAll(currentTab)
    }

    /** Asks before deleting the selection; with nothing selected there is nothing to ask. */
    fun requestDelete() {
        val selected = selection.entriesIn(contents)
        confirmation = if (selected.isEmpty()) null else clearConfirmation(selected)
    }

    fun confirmDelete(root: FileHandle) {
        confirmation = null
        val selected = selection.entriesIn(contents)
        if (selected.isEmpty() || !state.claim()) return
        jobs.enqueue(
            Message.of("job.trash.delete"),
            onDone = { state.busy = false; onChanged() },
            origin = RunOrigin("trash-delete", library()),
        ) { control ->
            val result = TrashClearer(fs).clear(root, selected, control)
            report = clearResultLines(result)
            refresh(root)
            clearOutcome(result)
        }
    }

    fun restore(root: FileHandle) {
        val selected = selection.entriesIn(contents)
        if (selected.isEmpty() || !state.claim()) return
        val from = library()
        jobs.enqueue(
            Message.of("job.trash.restore"),
            onDone = { state.busy = false; onChanged() },
            origin = RunOrigin("trash-restore", from),
        ) { control ->
            val restorer = TrashRestorer(fs)
            val plan = restorer.plan(root, selected)
            val result = restorer.restore(root, plan, control)
            waiting = plan.conflicts
            waitingLibrary = from
            report = restoreResultLines(result, plan.conflicts.size)
            refresh(root)
            restoreOutcome(result, plan.conflicts.size)
        }
    }

    /** Settles [conflict] alone as [choice], then forgets it. A failure is added to the report. */
    fun resolve(root: FileHandle, conflict: RestoreConflict, choice: ConflictChoice) {
        TrashRestorer(fs).resolveAll(root, listOf(conflict), choice).failures.forEach {
            report = report + "  FAILED ${it.label}: ${it.reason} (still in the Trash)"
        }
        waiting = waiting - conflict
        refresh(root)
    }

    /**
     * Settles every waiting conflict as [choice], as a job (#167). They are not asked about again, also when the job
     * is stopped: the files it did not reach stay in the Trash, to be restored again.
     */
    fun resolveAll(root: FileHandle, choice: ConflictChoice) {
        val settled = conflicts
        if (settled.isEmpty() || !state.claim()) return
        waiting = emptyList()
        jobs.enqueue(
            Message.of("job.trash.conflicts"),
            onDone = { state.busy = false; onChanged() },
            origin = RunOrigin("trash-conflicts", library()),
        ) { control ->
            val result = TrashRestorer(fs).resolveAll(root, settled, choice, control)
            report = report + resolveResultLines(result)
            refresh(root)
            resolveOutcome(result)
        }
    }
}
