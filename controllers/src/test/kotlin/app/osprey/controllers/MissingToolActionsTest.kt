package app.osprey.controllers

import app.osprey.actions.reorg.ReorgPlanner
import app.osprey.actions.reorg.ReorgSource
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RunState
import app.osprey.media.CaptureRead
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.settings.InputMode
import app.osprey.text.assertEquals
import app.osprey.text.english
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val LIBRARY = "D:/Photos"
private const val VIDEO = "VID_20200101_120000.mp4"

/** The real Dates, Standardize and Reorg actions on a machine that cannot read the date of a video (#194). */
class MissingToolActionsTest {

    private val files = FakeFileSystemRepository()
    private val fs = FaultyFileSystemRepository(files)
    private val output = files.addFolder(files.root, "Library")
    private val camera = files.addFolder(files.root, "Camera")
    private val reader = FakeMediaMetadataReader()
    private val history = InMemoryJobHistoryStore()
    private val jobs = immediateJobQueue(history)

    init {
        reader.setCaptureRead(files.addFile(camera, VIDEO), CaptureRead.ToolMissing("ffprobe"))
    }

    private val reorg = ReorgController(
        ReorgPlanner(fs, reader),
        jobs,
        { listOf(ReorgSource(camera, "Camera", InputMode.MOVE)) },
        { LIBRARY },
    )

    private fun run(action: String) = history.runs().single { it.action.english() == action }

    private fun skipped(name: String) = FileRecord(name, FileResult.Failed, "ffprobe not found")

    @Test
    fun `a Dates scan and a Standardize scan record the video in the History`() {
        datesController(files, reader, jobs) { LIBRARY }.onScan(camera, "2020")
        standardizeController(files, reader, jobs) { LIBRARY }.onScan(camera, "2020")

        listOf("Dates 2020 scan", "Standardize 2020 scan").forEach {
            assertEquals(RunState.Failed, run(it).state)
            assertEquals(listOf(skipped("2020/$VIDEO")), run(it).files)
        }
    }

    @Test
    fun `a Reorg scan records the video in the History`() {
        reorg.onScan(output)

        val scan = run("Reorg scan")
        assertEquals(RunState.Failed, scan.state)
        assertEquals(listOf(skipped("Camera/$VIDEO")), scan.files)
    }

    @Test
    fun `a Reorg retry without the tool says the video failed again`() {
        val entry = files.list(camera).single().handle
        reader.setCaptureRead(entry, CaptureRead.Read(null))
        fs.failCopy = { IOException("locked") }
        reorg.onScan(output)
        reorg.onApply(output)
        val failed = run("Reorg apply")
        reader.setCaptureRead(entry, CaptureRead.ToolMissing("ffprobe"))

        reorg.onRetry(output, failed)

        val retry = run("Reorg retry")
        assertEquals(RunState.Failed, retry.state)
        assertEquals(listOf(skipped("Camera/$VIDEO")), retry.files)
        assertTrue(retry.summary.english(), retry.summary.english().endsWith("Reorg: 0 done, 1 failed"))
    }
}
