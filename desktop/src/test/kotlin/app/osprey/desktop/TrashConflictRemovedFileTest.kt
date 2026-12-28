package app.osprey.desktop

import app.osprey.actions.trash.ConflictChoice
import app.osprey.controllers.HeldDispatcher
import app.osprey.controllers.TrashController
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.testing.TimedTest
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RunRecorder
import app.osprey.history.RunState
import app.osprey.jobs.JobQueue
import app.osprey.text.english
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A restore conflict whose library file is removed after the question (#167), on the real file system: the in-memory
 * one cannot say a file is gone the way the real repositories do (an I/O error that fails that one file).
 */
class TrashConflictRemovedFileTest : TimedTest() {

    private val folder = Files.createTempDirectory("osprey-trash-conflict-removed")
    private val root = PathHandle(folder)
    private val dispatcher = HeldDispatcher()
    private val history = InMemoryJobHistoryStore()
    private val jobs = JobQueue(CoroutineScope(dispatcher), RunRecorder(history))
    private val controller = TrashController(DesktopFileSystemRepository(), jobs, { "first" }) {}

    @After
    fun tearDown() {
        folder.toFile().deleteRecursively()
    }

    private fun conflicting(name: String) {
        Files.writeString(Files.createDirectories(folder.resolve("2019")).resolve(name), "library")
        Files.writeString(Files.createDirectories(folder.resolve("Trash/2019/Dedupe")).resolve(name), "trash")
    }

    @Test
    fun `a library file removed since the question fails Keep Trash copy for that file only`() {
        listOf("a.jpg", "b.jpg").forEach(::conflicting)
        controller.refresh(root)
        controller.toggleTab()
        controller.restore(root)
        dispatcher.runAll()
        assertEquals(2, controller.conflicts.size)
        Files.delete(folder.resolve("2019/a.jpg"))

        controller.resolveAll(root, ConflictChoice.TRASH_COPY)
        dispatcher.runAll()

        val run = history.runs().single { it.action.english() == "Trash restore conflicts" }
        assertEquals(RunState.Failed, run.state)
        assertEquals("Trash: 1 settled, 1 failed", run.summary.english())
        assertTrue(Files.exists(folder.resolve("Trash/2019/Dedupe/a.jpg")))
        assertEquals("trash", Files.readString(folder.resolve("2019/b.jpg")))
    }
}
