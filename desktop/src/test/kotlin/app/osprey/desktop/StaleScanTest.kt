package app.osprey.desktop

import app.osprey.controllers.ActionUiState
import app.osprey.controllers.HeldDispatcher
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RunRecorder
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobQueue
import app.osprey.settings.InputMode
import app.osprey.text.Message
import app.osprey.text.english
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.CoroutineScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A scan belongs to the year, the library and the input folders it was made from (#174): once one of them changes,
 * the scan is forgotten and Apply cannot move anything outside what was scanned. The year cannot change while a job
 * is waiting or running, as the settings cannot (#172).
 */
class StaleScanTest : TimedTest() {

    private val temp = Files.createTempDirectory("osprey-stale-scan")
    private val a = library("a", "2019", "2020")
    private val b = library("b", "2019")
    private val input = Files.createDirectories(temp.resolve("input"))
    private val dispatcher = HeldDispatcher()
    private val history = InMemoryJobHistoryStore()
    private val jobs = JobQueue(CoroutineScope(dispatcher), RunRecorder(history))
    private val state = AppState(
        DesktopFileSystemRepository(),
        DesktopMediaMetadataReader(),
        FakeSettingsStore(),
        history,
        jobs,
    )

    private val nested = Files.writeString(
        Files.createDirectories(a.resolve("2019/trip")).resolve("IMG_1.jpg"),
        "nested",
    )
    private val original = Files.writeString(a.resolve("2019/IMG_2.jpg"), "same")
    private val copy = Files.writeString(a.resolve("2019/IMG_2_copy.jpg"), "same")

    @After
    fun tearDown() {
        temp.toFile().deleteRecursively()
    }

    private fun library(name: String, vararg years: String): Path {
        val library = Files.createDirectories(temp.resolve(name))
        years.forEach { Files.createDirectories(library.resolve(it)) }
        return library
    }

    private fun names(folder: Path) = Files.list(folder).use { it.map { p -> p.fileName.toString() }.toList() }

    private fun simpleActions() = listOf(state.flatten, state.rename, state.dedupe, state.dates, state.standardize)

    /** Opens [library] with an input folder, selects [year] and runs one scan of every action on it. */
    private fun scanned(library: Path = a, year: String = "2019") {
        state.settingsState.chooseOutput(library)
        state.settingsState.addInput(input)
        state.selectedYear = year
        simpleActions().forEach { it.onScan(state.yearHandle()!!, state.selectedYear) }
        state.reorg.onScan(state.libraryHandle()!!)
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
        state.reorg.onApply(state.libraryHandle()!!)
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

        state.settingsState.chooseOutput(b)

        assertSimpleActionsForgotten()
        assertForgotten("Reorg", state.reorg.state)
    }

    @Test
    fun `a Reorg scan is forgotten when an input folder is added`() {
        scanned()

        state.settingsState.addInput(Files.createDirectories(temp.resolve("other")))

        assertForgotten("Reorg", state.reorg.state)
    }

    @Test
    fun `a Reorg scan is forgotten when an input folder is removed`() {
        scanned()

        state.settingsState.removeInput(input.toString())

        assertForgotten("Reorg", state.reorg.state)
    }

    @Test
    fun `a Reorg scan is forgotten when the mode of an input changes`() {
        scanned()

        state.settingsState.setInputMode(input.toString(), InputMode.MOVE)

        assertForgotten("Reorg", state.reorg.state)
    }

    @Test
    fun `choosing the same year or library again keeps the scans`() {
        scanned()

        state.selectedYear = "2019"
        state.settingsState.chooseOutput(a)

        assertTrue(simpleActions().all { it.state.summary.english().isNotEmpty() })
        assertTrue(state.reorg.state.summary.english().isNotEmpty())
    }

    @Test
    fun `a change the settings refuse does not drop the scans`() {
        scanned()
        jobs.enqueue(Message.Text("Probe")) { JobOutcome("done") }

        state.settingsState.chooseOutput(b)
        state.settingsState.addInput(Files.createDirectories(temp.resolve("other")))

        assertTrue(simpleActions().all { it.state.summary.english().isNotEmpty() })
        assertTrue(state.reorg.state.summary.english().isNotEmpty())
        dispatcher.runAll()
    }

    @Test
    fun `setting an input to the mode it already has keeps the Reorg scan`() {
        scanned()
        val mode = state.settingsState.settings.inputs.single().mode

        state.settingsState.setInputMode(input.toString(), mode)

        assertTrue(state.reorg.state.summary.english().isNotEmpty())
    }

    @Test
    fun `Flatten scanned on 2019 moves nothing into 2020`() {
        scanned()
        state.selectedYear = "2020"

        applyEverything()

        assertTrue("the file stays in 2019", Files.exists(nested))
        assertFalse("nothing arrives in 2020", Files.exists(a.resolve("2020/IMG_1.jpg")))
        val applies = jobs.entries.value.map { it.name.english() }
            .filter { it.endsWith("apply") && !it.startsWith("Reorg") }
        assertEquals("no apply was queued", emptyList<String>(), applies)
    }

    @Test
    fun `Flatten scanned in library A moves nothing into library B`() {
        scanned()
        state.settingsState.chooseOutput(b)

        applyEverything()

        assertTrue("the file stays in A", Files.exists(nested))
        assertFalse("nothing arrives in B", Files.exists(b.resolve("2019/IMG_1.jpg")))
    }

    @Test
    fun `Dedupe scanned in library A sends nothing to the Trash of library B`() {
        scanned()
        state.settingsState.chooseOutput(b)

        applyEverything()

        assertTrue("both files stay in A", Files.exists(original) && Files.exists(copy))
        assertFalse("B has no Trash", Files.exists(b.resolve("Trash")))
    }

    @Test
    fun `Reorg scanned for library A moves nothing into library B`() {
        val photo = Files.writeString(input.resolve("IMG_20190101_120000.jpg"), "photo")
        state.settingsState.chooseOutput(a)
        state.settingsState.addInput(input)
        state.settingsState.setInputMode(input.toString(), InputMode.MOVE)
        state.reorg.onScan(state.libraryHandle()!!)
        dispatcher.runAll()
        state.settingsState.chooseOutput(b)

        state.reorg.onApply(state.libraryHandle()!!)
        dispatcher.runAll()

        assertTrue("the photo stays in its input folder", Files.exists(photo))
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
        state.settingsState.chooseOutput(a)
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
        a.resolve("2019").toFile().deleteRecursively()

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

        assertTrue("Trash of 2019", Files.exists(a.resolve("Trash/2019/Dedupe/IMG_2_copy.jpg")))
        assertFalse("not the Trash of 2020", Files.exists(a.resolve("Trash/2020")))
    }
}
