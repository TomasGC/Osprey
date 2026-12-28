package app.osprey.controllers

import app.osprey.actions.reorg.ReorgPlanner
import app.osprey.actions.reorg.ReorgSource
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RunState
import app.osprey.media.CaptureRead
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.media.MediaMetadataReader
import app.osprey.settings.InputMode
import app.osprey.text.assertEquals
import app.osprey.text.english
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val LIBRARY = "D:/Photos"
private const val NAME = "IMG_20180101_000000.jpg"
private const val OTHER = "IMG_20190101_000000.jpg"

/** What Reorg says about the files it could not read (#192). */
class ReorgUnreadableControllerTest {

    private val files = FakeFileSystemRepository()
    private val fs = FaultyFileSystemRepository(files)
    private val output = files.addFolder(files.root, "Library")
    private val camera = files.addFolder(files.root, "Camera")
    private val locked = files.addFile(camera, NAME, "locked".toByteArray())
    private val history = InMemoryJobHistoryStore()
    private val controller = ReorgController(
        ReorgPlanner(fs, FakeMediaMetadataReader()),
        immediateJobQueue(history),
        { listOf(ReorgSource(camera, "Camera", InputMode.MOVE)) },
        { LIBRARY },
    )
    private val couldNotBeRead = FileRecord("Camera/$NAME", FileResult.Failed, "could not be read")

    private fun lock() {
        fs.failRead = { if (it == locked) IOException("gone") else null }
    }

    private fun run(action: String) = history.runs().single { it.action.english() == action }

    @Test
    fun `a scan records each unreadable file as failed`() {
        lock()

        controller.onScan(output)

        val run = run("Reorg scan")
        assertEquals(RunState.Failed, run.state)
        assertEquals(listOf(couldNotBeRead), run.files)
        assertFalse(controller.state.applyEnabled)
    }

    @Test
    fun `a stopped scan records nothing`() {
        fs.failRead = { IOException("gone") }
        files.addFile(camera, OTHER, "other".toByteArray())
        val jobs = immediateJobQueue(history)
        // Stop pressed while the first file is read: one unreadable file is already known to the scan.
        val pressingStop = object : MediaMetadataReader by FakeMediaMetadataReader() {
            override fun readCaptureDate(entry: FileHandle): CaptureRead {
                jobs.stop(jobs.entries.value.last().id)
                return CaptureRead.Read(null)
            }
        }
        val stopping = ReorgController(
            ReorgPlanner(fs, pressingStop),
            jobs,
            { listOf(ReorgSource(camera, "Camera", InputMode.MOVE)) },
        )

        stopping.onScan(output)

        assertEquals(emptyList<FileRecord>(), run("Reorg scan").files)
        assertEquals("Scan stopped", stopping.state.summary)
    }

    @Test
    fun `the other files can still be applied`() {
        lock()
        files.addFile(camera, OTHER, "other".toByteArray())

        controller.onScan(output)

        assertTrue(controller.state.applyEnabled)
    }

    @Test
    fun `a retry records a file that is still unreadable as such`() {
        fs.failCopy = { IOException("locked") }
        controller.onScan(output)
        controller.onApply(output)
        val failed = run("Reorg apply")
        lock()

        controller.onRetry(output, failed)

        val retry = run("Reorg retry")
        assertEquals(RunState.Failed, retry.state)
        assertEquals(listOf(couldNotBeRead), retry.files)
        assertTrue(retry.summary.english(), retry.summary.english().endsWith("Reorg: 0 done, 1 failed"))
    }
}
