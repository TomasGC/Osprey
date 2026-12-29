package app.osprey.android

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.history.HistoryController
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.JobHistoryStore
import app.osprey.history.RunRecorder
import app.osprey.history.contentStateOf
import app.osprey.jobs.JobQueue
import app.osprey.media.MediaMetadataReader
import app.osprey.settings.FolderSetting
import app.osprey.settings.SettingsStore
import app.osprey.settings.settingsLocked
import app.osprey.text.Language
import app.osprey.viewer.TurnSaver
import app.osprey.viewer.ViewTurns
import java.util.Locale

/** Top-level app state: the chosen library root, year selection, plus one controller per tab. */
@Suppress("LongParameterList") // Each is a part the application owns; a holder would only rename them.
class AndroidAppState(
    val fs: FileSystemRepository,
    val mediaMetadataReader: MediaMetadataReader,
    settingsStore: SettingsStore,
    val jobs: JobQueue,
    private val resolveFolder: (FolderSetting) -> FileHandle?,
    releaseGrant: (String) -> Unit,
    val history: JobHistoryStore = InMemoryJobHistoryStore(),
    systemLanguage: Language = Language.fromSystem(Locale.getDefault()),
) : RetryTargets {

    /**
     * The quarter turns given to photos in the viewer this session; cards and viewer both follow them (#51), and the
     * viewer can write a turn into a JPEG's file (#61).
     */
    val viewTurns = ViewTurns(TurnSaver(fs)::save, RunRecorder(history), fs::contentStateOf)

    val settingsState = SettingsState(
        settingsStore,
        locked = { settingsLocked(jobs.entries.value) },
        onChanged = { reorg.forget() },
        onOutputChosen = { folder ->
            resolveFolder(folder)?.let {
                libraryReference = folder.reference
                openLibrary(it)
            }
        },
        releaseGrant = releaseGrant,
        systemLanguage = systemLanguage,
    )

    var libraryRoot by mutableStateOf<FileHandle?>(null)

    /** Names the library in the History (#83): the saved reference of the output folder, empty until one is chosen. */
    var libraryReference by mutableStateOf("")

    override val libraryLabel: String get() = libraryReference

    override fun libraryHandle(): FileHandle? = libraryRoot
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

    /** The file shown large over the app, or none. It is kept here so that it outlives the activity (#181). */
    var preview by mutableStateOf<OpenPreview?>(null)

    /** Whether the Trash screen is showing instead of the selected action. */
    var showsTrash by mutableStateOf(false)

    /** Whether the History screen is showing instead of the selected action. */
    var showsHistory by mutableStateOf(false)

    /** The logic of the History screen over this app's run history. */
    val historyScreen = HistoryController(history)

    /** True while the Settings screen is up, which is also the only screen until an output folder is set. */
    val showsSettings: Boolean get() = settingsState.showing || libraryRoot == null

    override val flatten = flattenController(fs, jobs) { libraryReference }
    override val reorg = ReorgController(
        ReorgPlanner(fs, mediaMetadataReader), jobs, { reorgSources() }, { libraryReference },
    ) { refreshYears() }
    override val rename = renameController(fs, jobs) { libraryReference }
    override val dedupe = dedupeController(fs, jobs, ::trashLocation) { libraryReference }
    override val dates = datesController(fs, mediaMetadataReader, jobs) { libraryReference }
    override val standardize = standardizeController(fs, mediaMetadataReader, jobs) { libraryReference }
    val trash = TrashController(fs, jobs, { libraryReference }) { refreshYears() }
    override val trashRetry = TrashRetryController(fs, jobs, trash, { refreshYears() }) { libraryReference }
    override val visual = VisualDupesController(
        fs, mediaMetadataReader, jobs, { libraryReference }, viewTurns::savedSizeOf, trashLocation = ::trashLocation,
    )

    private var started = false

    /**
     * Loads the saved settings, which open their output folder as the library. This state outlives the activity
     * (a run in progress must), so a second activity over the same state leaves what the first one set up alone.
     */
    fun start() {
        if (started) return
        started = true
        settingsState.start()
    }

    fun openLibrary(root: FileHandle) {
        trash.forget()
        forgetYearScans()
        reorg.forget()
        libraryRoot = root
        years = listYears(fs, root)
        year = years.lastOrNull()
    }

    /** Drops the scans of the actions that run on one year: the year, or its library, is no longer theirs. */
    private fun forgetYearScans() {
        listOf(flatten, rename, dedupe, dates, standardize).forEach { it.forget() }
    }

    /** Opens the Trash screen, freshly read, or goes back to the actions when it is already open. */
    fun toggleTrash() {
        val root = libraryRoot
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
        if (showsHistory || libraryRoot == null) {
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
        TrashLocation(checkNotNull(libraryRoot), checkNotNull(selectedYear))

    /** The saved input folders as Reorg sources; one whose grant no longer resolves has no handle (unreachable). */
    private fun reorgSources(): List<ReorgSource> = settingsState.settings.inputs.map { input ->
        ReorgSource(resolveFolder(input.folder), input.folder.displayName, input.mode)
    }

    /** Re-reads the year folders on disk, keeping the selection when its folder still exists. */
    fun refreshYears() {
        val root = libraryRoot ?: return
        years = listYears(fs, root)
        if (year !in years) {
            year = years.lastOrNull()
            forgetYearScans()
        }
    }

    /** The currently selected year folder, or null until a library and a year are both chosen. */
    override fun yearHandle(): FileHandle? {
        val root = libraryRoot ?: return null
        val year = selectedYear ?: return null
        return fs.list(root).find { it.isDirectory && it.name == year }?.handle
    }
}

private fun listYears(fs: FileSystemRepository, root: FileHandle): List<String> =
    fs.list(root)
        .filter { it.isDirectory && isAllDigits(it.name) }
        .map { it.name }
        .sorted()

private fun isAllDigits(name: String): Boolean = name.isNotEmpty() && name.all(Char::isDigit)
