package app.osprey.desktop

import app.osprey.text.english
import app.osprey.controllers.HeldDispatcher
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.fixtures.Photos
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RunRecorder
import app.osprey.jobs.JobQueue
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isDirectory
import kotlinx.coroutines.CoroutineScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Real photos in two libraries, scanned by every year action and then left for another year or library (#174):
 * pressing Apply afterwards must change no file, no name and no date, in either library.
 */
class StaleScanRealPhotosTest : TimedTest() {

    private lateinit var root: Path
    private val a get() = root.resolve("a")
    private val b get() = root.resolve("b")
    private val dispatcher = HeldDispatcher()
    private val history = InMemoryJobHistoryStore()
    private val state = AppState(
        DesktopFileSystemRepository(),
        DesktopMediaMetadataReader(),
        FakeSettingsStore(),
        history,
        JobQueue(CoroutineScope(dispatcher), RunRecorder(history)),
    )

    @Before
    fun setUp() {
        val photos = Photos.heic(Photos.need())
        root = Files.createTempDirectory("osprey-stale-scan-real-photos")
        val (first, second, third) = photos
        val year = Files.createDirectories(a.resolve("2019"))
        Files.copy(first, year.resolve("first.heic"))
        Files.copy(first, year.resolve("first_copy.heic"))
        Files.copy(second, Files.createDirectories(year.resolve("trip")).resolve("second.heic"))
        Files.copy(third, Files.createDirectories(a.resolve("2020")).resolve("third.heic"))
        Files.copy(third, Files.createDirectories(b.resolve("2019")).resolve("third.heic"))
        state.settingsState.chooseOutput(a)
        state.selectedYear = "2019"
        simpleActions().forEach { it.onScan(state.yearHandle()!!, state.selectedYear) }
        dispatcher.runAll()
    }

    @After
    fun tearDown() {
        if (::root.isInitialized) root.toFile().deleteRecursively()
    }

    private fun simpleActions() = listOf(state.flatten, state.rename, state.dedupe, state.dates, state.standardize)

    /** Every folder and file under the temp root: a file by its content and its modified time. */
    private fun snapshot(): Map<String, String> = Files.walk(root).use { paths ->
        paths.filter { it != root }.toList().associate { path ->
            val name = root.relativize(path).toString()
            name to if (path.isDirectory()) "folder" else fingerprint(path)
        }
    }

    private fun fingerprint(file: Path): String {
        val content = Files.readAllBytes(file).contentHashCode()
        return "$content@${Files.getLastModifiedTime(file)}"
    }

    private fun pressApplyEverywhere() {
        state.yearHandle()?.let { year -> simpleActions().forEach { it.onApply(year, state.selectedYear) } }
        dispatcher.runAll()
    }

    @Test
    fun `scans of 2019 change nothing once 2020 is picked`() {
        assertTrue("the scans found work", state.flatten.state.applyEnabled && state.dedupe.state.applyEnabled)
        val before = snapshot()

        state.selectedYear = "2020"
        pressApplyEverywhere()

        assertEquals(before, snapshot())
        assertEquals(emptyList<String>(), history.runs().map { it.action.english() }.filter { it.endsWith("apply") })
    }

    @Test
    fun `scans of library A change nothing once library B is chosen`() {
        assertTrue("the scans found work", state.flatten.state.applyEnabled && state.dedupe.state.applyEnabled)
        val before = snapshot()

        state.settingsState.chooseOutput(b)
        pressApplyEverywhere()

        assertEquals(before, snapshot())
        assertEquals(emptyList<String>(), history.runs().map { it.action.english() }.filter { it.endsWith("apply") })
    }
}
