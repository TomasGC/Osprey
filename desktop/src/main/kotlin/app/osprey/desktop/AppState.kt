package app.osprey.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import app.osprey.actions.reorg.ReorgPlanner
import app.osprey.actions.reorg.ReorgSource
import app.osprey.actions.trash.TrashLocation
import app.osprey.controllers.ActionTab
import app.osprey.controllers.ReorgController
import app.osprey.controllers.RetryTargets
import app.osprey.controllers.TrashController
import app.osprey.controllers.TrashRetryController
import app.osprey.controllers.VisualDupesController
import app.osprey.controllers.datesController
import app.osprey.controllers.dedupeController
import app.osprey.controllers.flattenController
import app.osprey.controllers.renameController
import app.osprey.controllers.standardizeController
import app.osprey.desktop.filesystem.PathHandle
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.history.HistoryController
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.JobHistoryStore
import app.osprey.history.RunRecorder
import app.osprey.history.contentStateOf
import app.osprey.jobs.JobQueue
import app.osprey.media.MediaMetadataReader
import app.osprey.settings.SettingsStore
import app.osprey.settings.settingsLocked
import app.osprey.text.Language
import app.osprey.viewer.TurnSaver
import app.osprey.viewer.ViewTurns
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Top-level app state: the sidebar's library/year selection, plus one controller per tab. */
@Suppress("LongParameterList") // Each is a part the application owns; a holder would only rename them.
class AppState(
    val fs: FileSystemRepository,
    val mediaMetadataReader: MediaMetadataReader,
    private val settingsStore: SettingsStore,
    val history: JobHistoryStore = InMemoryJobHistoryStore(),
    val jobs: JobQueue = JobQueue(CoroutineScope(SupervisorJob() + Dispatchers.IO), RunRecorder(history)),
    /** Asks the user for a folder under a title, null when cancelled: the system dialog, or a test's answer. */
    val folderPicker: (String, Path?) -> Path? = ::pickFolder,
    systemLanguage: Language = Language.fromSystem(Locale.getDefault()),
) : RetryTargets {

    /**
     * The quarter turns given to photos in the viewer this session; cards and viewer both follow them (#51), and the
     * viewer can write a turn into a JPEG's file (#61).
     */
    val viewTurns = ViewTurns(TurnSaver(fs)::save, RunRecorder(history), fs::contentStateOf)

    val settingsState = SettingsState(
        settingsStore,
        { settingsLocked(jobs.entries.value) },
        { reorg.forget() },
        { openLibrary(it) },
        systemLanguage,
    )
    var libraryPath by mutableStateOf<Path?>(null)

    /** Names the library in the History (#83): its path, empty until one is chosen. */
    override val libraryLabel: String get() = libraryPath?.toString().orEmpty()

    var years by mutableStateOf<List<String>>(emptyList())
    private var year by mutableStateOf<String?>(null)

    /**
     * The year the actions run on. Picking another one drops the scans made on the old one, and is refused while a
     * job is waiting or running, as the settings are: a job and its result belong to the year it was asked on (#174).
     */
    override var selectedYear: String?
        get() = year
        set(value) {
            if (value == year || settingsLocked(jobs.entries.value)) return
            year = value
            forgetYearScans()
        }
    var selectedTab by mutableStateOf(ActionTab.REORG)
    var sidebarCollapsed by mutableStateOf(false)

    /** Whether the Trash screen is showing instead of the selected action. */
    var showsTrash by mutableStateOf(false)

    /** Whether the History screen is showing instead of the selected action. */
    var showsHistory by mutableStateOf(false)

    /** The logic of the History screen over this app's run history. */
    val historyScreen = HistoryController(history)

    override val flatten = flattenController(fs, jobs) { libraryLabel }
    override val reorg = ReorgController(
        ReorgPlanner(fs, mediaMetadataReader), jobs, { reorgSources() }, { libraryLabel },
    ) { refreshYears() }
    override val rename = renameController(fs, jobs) { libraryLabel }
    override val dedupe = dedupeController(fs, jobs, ::trashLocation) { libraryLabel }
    override val dates = datesController(fs, mediaMetadataReader, jobs) { libraryLabel }
    override val standardize = standardizeController(fs, mediaMetadataReader, jobs) { libraryLabel }
    val trash = TrashController(fs, jobs, { libraryLabel }) { refreshYears() }
    override val trashRetry = TrashRetryController(fs, jobs, trash, { refreshYears() }) { libraryLabel }
    override val visual = VisualDupesController(
        fs, mediaMetadataReader, jobs, { libraryLabel }, viewTurns::savedSizeOf, scanWorkers(),
        trashLocation = ::trashLocation,
    )

    /**
     * Loads the saved settings, which open their output folder as the library. It reads state it has just
     * written, and a scope that composed it would be subscribed to that state: when a job ended and wrote
     * [years], the scope would recompose (#56). Nothing observes these reads.
     */
    fun start() = Snapshot.withoutReadObservation { settingsState.start() }

    fun openLibrary(path: Path) {
        trash.forget()
        forgetYearScans()
        reorg.forget()
        libraryPath = path
        years = listYears(path)
        year = years.lastOrNull()
    }

    /** Drops the scans of the actions that run on one year: the year, or its library, is no longer theirs. */
    private fun forgetYearScans() {
        listOf(flatten, rename, dedupe, dates, standardize).forEach { it.forget() }
    }

    /** Opens the Trash screen, freshly read, or goes back to the actions when it is already open. */
    fun toggleTrash() {
        val root = libraryHandle()
        if (showsTrash || root == null) {
            showsTrash = false
            return
        }
        settingsState.showing = false
        showsHistory = false
        trash.refresh(root)
        showsTrash = true
    }

    /** Opens the History screen on its list, or goes back to the actions when it is already open. */
    fun toggleHistory() {
        if (showsHistory || libraryHandle() == null) {
            showsHistory = false
            return
        }
        settingsState.showing = false
        showsTrash = false
        historyScreen.back()
        showsHistory = true
    }

    /** Where the selected year's trash lives; only called once a library and a year are chosen. */
    fun trashLocation(): TrashLocation =
        TrashLocation(checkNotNull(libraryHandle()), checkNotNull(selectedYear))

    /** The library root itself, for the actions that run on the whole library; null until a library is chosen. */
    override fun libraryHandle(): FileHandle? = libraryPath?.let { PathHandle(it) }

    /** The saved input folders as Reorg sources; one that is gone or not a folder has no handle (unreachable). */
    private fun reorgSources(): List<ReorgSource> = settingsState.settings.inputs.map { input ->
        val path = Path.of(input.folder.reference)
        ReorgSource(if (Files.isDirectory(path)) PathHandle(path) else null, input.folder.displayName, input.mode)
    }

    /** Re-reads the year folders on disk, keeping the selection when its folder still exists. */
    fun refreshYears() {
        val library = libraryPath ?: return
        years = listYears(library)
        if (year !in years) {
            year = years.lastOrNull()
            forgetYearScans()
        }
    }

    /** The currently selected year folder, or null until a library and a year are both chosen. */
    override fun yearHandle(): FileHandle? {
        val library = libraryPath ?: return null
        val year = selectedYear ?: return null
        return PathHandle(library.resolve(year))
    }
}

private fun listYears(libraryPath: Path): List<String> {
    if (!Files.isDirectory(libraryPath)) return emptyList()
    return Files.newDirectoryStream(libraryPath).use { stream ->
        stream
            .filter { Files.isDirectory(it) && isAllDigits(it.fileName.toString()) }
            .map { it.fileName.toString() }
            .sorted()
    }
}

private fun isAllDigits(name: String): Boolean = name.isNotEmpty() && name.all(Char::isDigit)
