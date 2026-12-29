package app.osprey.desktop

import app.osprey.actions.reorg.ReorgPlanner
import app.osprey.actions.reorg.ReorgSource
import app.osprey.controllers.ReorgController
import app.osprey.controllers.datesController
import app.osprey.controllers.standardizeController
import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.testing.TimedTest
import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.history.RunState
import app.osprey.settings.InputMode
import app.osprey.text.assertEquals
import app.osprey.text.english
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val LOCKED = "IMG_20180101_000000.jpg"
private const val OTHER = "IMG_20190101_000000.jpg"

/** Files that cannot be read, through the real controllers, real files and a history on disk (#192). */
class UnreadableScanIntegrationMockTest : TimedTest() {

    private val harness = ActionHarness()
    private val fs = FaultyFileSystemRepository(harness.fs).apply {
        failRead = { if (name(it as PathHandle) == LOCKED) IOException("gone") else null }
    }

    @After
    fun tearDown() = harness.delete()

    private fun name(handle: PathHandle) = handle.path.fileName.toString()

    private fun run(action: String) = harness.runsAfterRestart().single { it.action.english() == action }

    private fun names(folder: Path) = Files.list(folder).use { all -> all.map { it.fileName.toString() }.toList() }

    private val couldNotBeRead = listOf(FileRecord("2021/$LOCKED", FileResult.Failed, "could not be read"))

    @Test
    fun `Dates names an unreadable file in the History and leaves its time`() {
        val locked = harness.file(LOCKED)
        val before = Files.getLastModifiedTime(locked)
        val launch = harness.launch()

        launch.scanAndApply(datesController(fs, harness.reader, launch.jobs) { harness.libraryLabel })

        val scan = run("Dates 2021 scan")
        assertEquals(RunState.Failed, scan.state)
        assertEquals(couldNotBeRead, scan.files)
        assertTrue(scan.summary.english(), scan.summary.english().endsWith("unreadable=1"))
        assertEquals(before, Files.getLastModifiedTime(locked))
    }

    @Test
    fun `Standardize names an unreadable file in the History and leaves its name`() {
        harness.file("download_20180101_000000.jpg", "good")
        harness.file(LOCKED)
        val launch = harness.launch()

        launch.scanAndApply(standardizeController(fs, harness.reader, launch.jobs) { harness.libraryLabel })

        assertEquals(couldNotBeRead, run("Standardize 2021 scan").files)
        assertEquals(setOf("IMG_2018-01-01_00-00-00.jpg", LOCKED), names(harness.year).toSet())
    }

    @Test
    fun `Reorg Move leaves an unreadable input file in its folder`() {
        val camera = Files.createDirectory(harness.root.resolve("Camera"))
        Files.writeString(camera.resolve(LOCKED), "locked")
        Files.writeString(camera.resolve(OTHER), "other")
        val launch = harness.launch()
        val sources = listOf(ReorgSource(PathHandle(camera), "Camera", InputMode.MOVE))
        val controller = ReorgController(
            ReorgPlanner(fs, harness.reader), launch.jobs, { sources }, { harness.libraryLabel },
        )

        controller.onScan(PathHandle(harness.library))
        launch.awaitJobs()
        controller.onApply(PathHandle(harness.library))
        launch.awaitJobs()

        assertEquals(listOf(LOCKED), names(camera))
        assertEquals(listOf(OTHER), names(harness.library.resolve("2019")))
        val scan = run("Reorg scan")
        assertEquals(RunState.Failed, scan.state)
        assertEquals(listOf("Camera/$LOCKED"), scan.files.map { it.path })
    }
}
