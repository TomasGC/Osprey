package app.osprey.android

import app.osprey.controllers.ActionUiState
import app.osprey.controllers.HeldDispatcher
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RunRecorder
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobQueue
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.settings.FolderLocation
import app.osprey.settings.FolderSetting
import app.osprey.settings.InputMode
import app.osprey.text.Message
import app.osprey.text.english
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A scan belongs to the year, the library and the input folders it was made from (#174): once one of them changes,
 * the scan is forgotten and Apply cannot move anything outside what was scanned. The year cannot change while a job
 * is waiting or running, as the settings cannot (#172).
 */
class StaleScanTest {

    private val fs = FakeFileSystemRepository()
    private val a = fs.addFolder(fs.root, "a")
    private val b = fs.addFolder(fs.root, "b")
    private val input = fs.addFolder(fs.root, "input")
    private val other = fs.addFolder(fs.root, "other")
    private val libraries = mapOf("a" to a, "b" to b, "input" to input, "other" to other)
    private val dispatcher = HeldDispatcher()
    private val history = InMemoryJobHistoryStore()
    private val jobs = JobQueue(CoroutineScope(dispatcher), RunRecorder(history))
    private val state = AndroidAppState(
        fs,
        FakeMediaMetadataReader(),
        MemorySettingsStore(),
        jobs,
        { libraries[it.reference] },
        {},
        history,
    )

    private val year2019 = fs.addFolder(a, "2019")
    private val year2020 = fs.addFolder(a, "2020")
    private val trip = fs.addFolder(year2019, "trip")
    private val bYear2019 = fs.addFolder(b, "2019")

    init {
        fs.addFile(trip, "IMG_1.jpg", "nested".toByteArray())
        fs.addFile(year2019, "IMG_2.jpg", "same".toByteArray())
        fs.addFile(year2019, "IMG_2_copy.jpg", "same".toByteArray())
    }

    private fun folder(name: String) = FolderSetting(name, FolderLocation.of("primary", name), name)

    private fun names(folder: FileHandle) = fs.list(folder).map { it.name }

    private fun child(folder: FileHandle, name: String) = fs.list(folder).first { it.name == name }.handle

    private fun simpleActions() = listOf(state.flatten, state.rename, state.dedupe, state.dates, state.standardize)

    /** Opens [library] with an input folder, selects [year] and runs one scan of every action on it. */
    private fun scanned(library: String = "a", year: String = "2019") {
        state.settingsState.chooseOutput(folder(library))
        state.settingsState.addInput(folder("input"))
        state.selectedYear = year
        simpleActions().forEach { it.onScan(state.yearHandle()!!, state.selectedYear) }
        state.reorg.onScan(state.libraryRoot!!)
        dispatcher.runAll()
        assertTrue("every scan ran", simpleActions().all { it.state.summary.english().isNotEmpty() })
        assertTrue("the Reorg scan ran", state.reorg.state.summary.english().isNotEmpty())
    }

    private fun assertForgotten(name: String, ui: ActionUiState) {
        assertEquals("$name summary", "", ui.summary.english())
        assertEquals("$name lines", emptyList<String>(), ui.lines)
        assertFalse("$name Apply", ui.applyEnabled)
        assertEquals("$name suffix", "", ui.appliedSuffix.english())
    }

    private fun assertSimpleActionsForgotten() {
        listOf("Flatten", "Rename", "Dedupe", "Dates", "Standardize").zip(simpleActions()).forEach { (name, action) ->
            assertForgotten(name, action.state)
        }
    }

    /** Presses Apply of every action the way its screen does, on whatever year and library are selected now. */
    private fun applyEverything() {
        val year = state.yearHandle()
        if (year != null) simpleActions().forEach { it.onApply(year, state.selectedYear) }
        state.reorg.onApply(state.libraryRoot!!)
        dispatcher.runAll()
    }

    @Test
    fun `a scan is forgotten when another year is picked`() {
        scanned()

        state.selectedYear = "2020"

        assertSimpleActionsForgotten()
        assertTrue("Reorg is not tied to a year", state.reorg.state.summary.english().isNotEmpty())
    }

    @Test
    fun `a scan is forgotten when another library is chosen`() {
        scanned()

        state.settingsState.chooseOutput(folder("b"))

        assertSimpleActionsForgotten()
        assertForgotten("Reorg", state.reorg.state)
    }

    @Test
    fun `a Reorg scan is forgotten when an input folder is added`() {
        scanned()

        state.settingsState.addInput(folder("other"))

        assertForgotten("Reorg", state.reorg.state)
    }

    @Test
    fun `a Reorg scan is forgotten when an input folder is removed`() {
        scanned()

        state.settingsState.removeInput("input")

        assertForgotten("Reorg", state.reorg.state)
    }

    @Test
    fun `a Reorg scan is forgotten when the mode of an input changes`() {
        scanned()

        state.settingsState.setInputMode("input", InputMode.MOVE)

        assertForgotten("Reorg", state.reorg.state)
    }

    @Test
    fun `choosing the same year or library again keeps the scans`() {
        scanned()

        state.selectedYear = "2019"
        state.settingsState.chooseOutput(folder("a"))

        assertTrue(simpleActions().all { it.state.summary.english().isNotEmpty() })
        assertTrue(state.reorg.state.summary.english().isNotEmpty())
    }

    @Test
    fun `a change the settings refuse does not drop the scans`() {
        scanned()
        jobs.enqueue(Message.Text("Probe")) { JobOutcome("done") }

        state.settingsState.chooseOutput(folder("b"))
        state.settingsState.addInput(folder("other"))

        assertTrue(simpleActions().all { it.state.summary.english().isNotEmpty() })
        assertTrue(state.reorg.state.summary.english().isNotEmpty())
        dispatcher.runAll()
    }

    @Test
    fun `setting an input to the mode it already has keeps the Reorg scan`() {
        scanned()
        val mode = state.settingsState.settings.inputs.single().mode

        state.settingsState.setInputMode("input", mode)

        assertTrue(state.reorg.state.summary.english().isNotEmpty())
    }

    @Test
    fun `Flatten scanned on 2019 moves nothing into 2020`() {
        scanned()
        state.selectedYear = "2020"

        applyEverything()

        assertEquals("the file stays in 2019", listOf("IMG_1.jpg"), names(trip))
        assertEquals("nothing arrives in 2020", emptyList<String>(), names(year2020))
        val applies = jobs.entries.value.map { it.name.english() }
            .filter { it.endsWith("apply") && !it.startsWith("Reorg") }
        assertEquals("no apply was queued", emptyList<String>(), applies)
    }

    @Test
    fun `Flatten scanned in library A moves nothing into library B`() {
        scanned()
        state.settingsState.chooseOutput(folder("b"))

        applyEverything()

        assertEquals("the file stays in A", listOf("IMG_1.jpg"), names(trip))
        assertEquals("nothing arrives in B", emptyList<String>(), names(bYear2019))
    }

    @Test
    fun `Dedupe scanned in library A sends nothing to the Trash of library B`() {
        scanned()
        state.settingsState.chooseOutput(folder("b"))

        applyEverything()

        assertTrue("both files stay in A", names(year2019).containsAll(listOf("IMG_2.jpg", "IMG_2_copy.jpg")))
        assertFalse("B has no Trash", "Trash" in names(b))
    }

    @Test
    fun `Reorg scanned for library A moves nothing into library B`() {
        fs.addFile(input, "IMG_20190101_120000.jpg", "photo".toByteArray())
        state.settingsState.chooseOutput(folder("a"))
        state.settingsState.addInput(folder("input"))
        state.settingsState.setInputMode("input", InputMode.MOVE)
        state.reorg.onScan(state.libraryRoot!!)
        dispatcher.runAll()
        state.settingsState.chooseOutput(folder("b"))

        state.reorg.onApply(state.libraryRoot!!)
        dispatcher.runAll()

        assertEquals("the photo stays in its input folder", listOf("IMG_20190101_120000.jpg"), names(input))
        assertEquals("B holds nothing new", listOf("2019"), names(b))
    }

    @Test
    fun `the year cannot be picked while a job is waiting`() {
        scanned()
        jobs.enqueue(Message.Text("Probe")) { JobOutcome("done") }

        state.selectedYear = "2020"

        assertEquals("2019", state.selectedYear)
        dispatcher.runAll()
    }

    @Test
    fun `the year cannot be picked while a job runs`() {
        scanned()
        jobs.enqueue(Message.Text("Probe")) {
            state.selectedYear = "2020"
            JobOutcome("done")
        }

        dispatcher.runAll()

        assertEquals("2019", state.selectedYear)
    }

    @Test
    fun `a scan that is still running keeps its year until it ends`() {
        state.settingsState.chooseOutput(folder("a"))
        state.selectedYear = "2019"
        state.flatten.onScan(state.yearHandle()!!, state.selectedYear)

        state.selectedYear = "2020"
        dispatcher.runAll()

        assertEquals("2019", state.selectedYear)
        assertTrue(state.flatten.state.applyEnabled)
    }

    @Test
    fun `a year that disappears takes the scans of that year with it, not the Reorg one`() {
        scanned()
        fs.delete(year2019)

        state.refreshYears()

        assertEquals("2020", state.selectedYear)
        assertSimpleActionsForgotten()
        assertTrue("Reorg is not tied to a year", state.reorg.state.summary.english().isNotEmpty())
    }

    @Test
    fun `the year can be picked again once the jobs are over`() {
        scanned()
        assertEquals("2019", state.selectedYear)

        state.selectedYear = "2020"

        assertEquals("2020", state.selectedYear)
    }

    @Test
    fun `an apply that waits sends a duplicate to the Trash of the year it was asked on`() {
        scanned()
        state.dedupe.onApply(state.yearHandle()!!, state.selectedYear)

        state.selectedYear = "2020"
        dispatcher.runAll()

        val trash = child(a, "Trash")
        assertEquals("only the Trash of 2019", listOf("2019"), names(trash))
        assertEquals(listOf("IMG_2_copy.jpg"), names(child(child(trash, "2019"), "Dedupe")))
    }
}
