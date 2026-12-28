package app.osprey.controllers

import app.osprey.actions.trash.TrashLocation
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.text.assertEquals
import app.osprey.text.english
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a Dedupe scan shows and records of a file it could not read (#195). */
class DedupeUnreadableControllerTest {

    private val files = FakeFileSystemRepository()
    private val year = files.addFolder(files.root, "2019")
    private var locked: FileHandle? = null
    private val faulty = FaultyFileSystemRepository(files)
    private val fs = object : FileSystemRepository by faulty {
        override fun contentHash(entry: FileHandle): String {
            if (entry == locked) throw IOException("bad sector")
            return faulty.contentHash(entry)
        }
    }
    private val history = InMemoryJobHistoryStore()
    private val controller = dedupeController(
        fs = fs,
        jobs = immediateJobQueue(history),
        trashLocation = { TrashLocation(files.root, "2019") },
        library = { "D:/Photos" },
    )

    @Test
    fun `a scan shows the unreadable file and records it as failed`() {
        files.addFile(year, "a.jpg", "same".toByteArray())
        files.addFile(year, "bb.jpg", "same".toByteArray())
        locked = files.addFile(year, "c.jpg", "same".toByteArray())

        controller.onScan(year, "2019")

        val run = history.runs().single()
        assertEquals(listOf(FileRecord("2019/c.jpg", FileResult.Failed, "could not be read")), run.files)
        assertTrue(controller.state.summary.english(), "unreadable=1" in controller.state.summary.english())
        assertTrue("the readable files can still be applied", controller.state.applyEnabled)
    }

    @Test
    fun `a file that failed to move and is unreadable on retry is recorded as such`() {
        files.addFile(year, "a.jpg", "same".toByteArray())
        val duplicate = files.addFile(year, "bb.jpg", "same".toByteArray())
        faulty.failMove = { if (it == duplicate) IOException("busy") else null }
        controller.onScan(year, "2019")
        controller.onApply(year, "2019")
        val failed = history.runs().single { it.action.english() == "Dedupe 2019 apply" }
        locked = duplicate

        controller.onRetry(year, failed, "2019")

        val retry = history.runs().single { it.action.english() == "Dedupe 2019 retry" }
        assertEquals(listOf(FileRecord("2019/bb.jpg", FileResult.Failed, "could not be read")), retry.files)
    }
}
