package app.osprey.android

import app.osprey.controllers.HeldDispatcher
import app.osprey.controllers.retry
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RunRecorder
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobQueue
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.settings.FolderLocation
import app.osprey.settings.FolderSetting
import app.osprey.settings.InputMode
import app.osprey.settings.ThemeChoice
import app.osprey.text.Message
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The settings stay as they are while a job is waiting or running, and the Trash forgets the folder left (#172). */
class AppStateSettingsLockTest {

    private val memory = FakeFileSystemRepository()
    private val fs = FaultyFileSystemRepository(memory)
    private val libraries = mapOf("a" to library("a"), "b" to library("b"))
    private val dispatcher = HeldDispatcher()
    private val history = InMemoryJobHistoryStore()
    private val jobs = JobQueue(CoroutineScope(dispatcher), RunRecorder(history))
    private val store = MemorySettingsStore()
    private val released = mutableListOf<String>()
    private val state = AndroidAppState(
        fs,
        FakeMediaMetadataReader(),
        store,
        jobs,
        { libraries[it.reference] },
        { released += it },
        history,
    )

    /** A library with one file of the same name in its Trash. */
    private fun library(name: String): FileHandle {
        val library = memory.addFolder(memory.root, name)
        val dedupe = listOf("Trash", "2019", "Dedupe").fold(library) { at, child -> memory.addFolder(at, child) }
        memory.addFile(dedupe, "IMG_001.jpg", name.toByteArray())
        return library
    }

    private fun folder(name: String) = FolderSetting(name, FolderLocation.of("primary", name), name)

    private fun choose(name: String) = state.settingsState.chooseOutput(folder(name))

    private fun assertStillOnA() = assertEquals("a", state.libraryReference)

    private fun configured() {
        choose("a")
        state.settingsState.addInput(folder("input"))
        released.clear()
    }

    private fun queueJob(work: () -> Unit = {}) {
        jobs.enqueue(Message.Text("Probe")) {
            work()
            JobOutcome("done")
        }
    }

    /** Asserts that [change] saves and shows nothing while a job waits, and while one runs. */
    private fun assertRefused(change: () -> Unit) {
        configured()
        val before = state.settingsState.settings

        queueJob()
        change()
        assertEquals("while a job waits", before, state.settingsState.settings)
        assertEquals("saved while a job waits", before, store.stored)
        dispatcher.runAll()

        queueJob(change)
        dispatcher.runAll()
        assertEquals("while a job runs", before, state.settingsState.settings)
        assertEquals("a", state.libraryReference)
    }

    @Test
    fun `the output folder cannot be changed`() = assertRefused { choose("b") }

    @Test
    fun `an input folder cannot be added`() = assertRefused { state.settingsState.addInput(folder("other")) }

    @Test
    fun `an input folder cannot be removed`() = assertRefused { state.settingsState.removeInput("input") }

    @Test
    fun `the mode of an input cannot be changed`() =
        assertRefused { state.settingsState.setInputMode("input", InputMode.MOVE) }

    @Test
    fun `the theme can be chosen while a job waits and while one runs, and nothing else changes`() {
        configured()
        val folders = state.settingsState.settings

        queueJob()
        state.settingsState.setTheme(ThemeChoice.DARK)
        assertEquals("while a job waits", folders.withTheme(ThemeChoice.DARK), state.settingsState.settings)
        assertEquals("saved while a job waits", ThemeChoice.DARK, store.stored.theme)
        dispatcher.runAll()

        queueJob { state.settingsState.setTheme(ThemeChoice.LIGHT) }
        dispatcher.runAll()
        assertEquals("while a job runs", folders.withTheme(ThemeChoice.LIGHT), state.settingsState.settings)
        assertStillOnA()
        assertTrue("no access was given back", released.isEmpty())
    }

    @Test
    fun `a refused folder gives its access back and the ones in use keep theirs`() {
        configured()
        queueJob()

        choose("b")
        state.settingsState.addInput(folder("other"))
        choose("a")
        state.settingsState.removeInput("input")

        assertEquals(listOf("b", "other"), released)
    }

    @Test
    fun `the settings open again once the job is over`() {
        configured()
        queueJob()
        dispatcher.runAll()

        choose("b")

        assertEquals("b", state.libraryReference)
    }

    @Test
    fun `stopping a waiting job opens the settings again`() {
        configured()
        queueJob()
        jobs.stop(jobs.entries.value.single().id)

        choose("b")

        assertEquals("b", state.libraryReference)
    }

    private fun tickAndAsk() {
        choose("a")
        state.toggleTrash()
        state.trash.toggleTab()
        state.trash.requestDelete()
        state.showsTrash = false
    }

    private fun assertForgotten() {
        assertEquals(emptyList<String>(), state.trash.selection.entriesIn(state.trash.contents).map { it.label })
        assertNull(state.trash.confirmation)
    }

    @Test
    fun `a tick and a pending question do not follow to another library`() {
        tickAndAsk()

        choose("b")
        state.toggleTrash()

        assertForgotten()
    }

    @Test
    fun `they do not come back with the first library`() {
        tickAndAsk()

        choose("b")
        choose("a")
        state.toggleTrash()

        assertForgotten()
    }

    @Test
    fun `the report of one library is not shown for another`() {
        tickAndAsk()
        state.toggleTrash()
        state.trash.toggleTab()
        state.trash.toggleTab()
        state.trash.restore(state.libraryRoot!!)
        dispatcher.runAll()
        assertTrue(state.trash.report.isNotEmpty())

        choose("b")
        state.toggleTrash()

        assertEquals(emptyList<String>(), state.trash.report)
    }

    @Test
    fun `choosing the same folder again keeps the ticks`() {
        tickAndAsk()

        choose("a")
        state.toggleTrash()

        assertEquals(1, state.trash.selection.entriesIn(state.trash.contents).size)
    }

    /** Tries to leave for the other library while the job just asked for waits, then lets it run. */
    private fun assertStaysOnItsLibrary() {
        choose("b")

        dispatcher.runAll()

        assertStillOnA()
        assertEquals(emptyList<String>(), state.trash.contents.entries.map { it.label })
    }

    @Test
    fun `a Trash job ends on the library still selected`() {
        tickAndAsk()
        state.toggleTrash()
        state.trash.confirmDelete(state.libraryRoot!!)

        assertStaysOnItsLibrary()
    }

    @Test
    fun `a Retry failed of a Trash run ends on the library still selected`() {
        tickAndAsk()
        state.toggleTrash()
        fs.failDelete = { IOException("locked") }
        state.trash.confirmDelete(state.libraryRoot!!)
        dispatcher.runAll()
        fs.failDelete = { null }
        state.retry(history.runs().single())

        assertStaysOnItsLibrary()

        assertEquals(2, history.runs().size)
    }

    @Test
    fun `waiting conflicts are still asked about back in their library`() {
        tickAndAsk()
        memory.addFile(memory.addFolder(libraries.getValue("a"), "2019"), "IMG_001.jpg", "library".toByteArray())
        state.toggleTrash()
        state.trash.restore(state.libraryRoot!!)
        dispatcher.runAll()

        choose("b")
        assertEquals(0, state.trash.conflicts.size)
        choose("a")

        assertEquals(1, state.trash.conflicts.size)
    }
}
