package app.osprey.desktop

import app.osprey.controllers.HeldDispatcher
import app.osprey.controllers.retry
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.media.DesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RunRecorder
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobQueue
import app.osprey.settings.InputMode
import app.osprey.settings.ThemeChoice
import app.osprey.text.Language
import app.osprey.text.Message
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.CoroutineScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The settings stay as they are while a job is waiting or running, and the Trash forgets the folder left (#172). */
class AppStateSettingsLockTest : TimedTest() {

    private val temp = Files.createTempDirectory("osprey-settings-lock")
    private val a = library("a")
    private val b = library("b")
    private val input = Files.createDirectories(temp.resolve("input"))
    private val dispatcher = HeldDispatcher()
    private val history = InMemoryJobHistoryStore()
    private val jobs = JobQueue(CoroutineScope(dispatcher), RunRecorder(history))
    private val store = FakeSettingsStore()
    private val fs = FaultyFileSystemRepository(DesktopFileSystemRepository())
    private val state = AppState(fs, DesktopMediaMetadataReader(), store, history, jobs)

    @After
    fun tearDown() {
        temp.toFile().deleteRecursively()
    }

    /** A library with one file of the same name in its Trash. */
    private fun library(name: String): Path {
        val library = temp.resolve(name)
        val trash = Files.createDirectories(library.resolve("Trash/2019/Dedupe"))
        Files.writeString(trash.resolve("IMG_001.jpg"), name)
        return library
    }

    private fun choose(name: String) = state.settingsState.chooseOutput(temp.resolve(name))

    private fun assertStillOnA() = assertEquals(a, state.libraryPath)

    private fun configured() {
        state.settingsState.chooseOutput(a)
        state.settingsState.addInput(input)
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
        assertEquals(a, state.libraryPath)
    }

    @Test
    fun `the output folder cannot be changed`() = assertRefused { state.settingsState.chooseOutput(b) }

    @Test
    fun `an input folder cannot be added`() = assertRefused {
        state.settingsState.addInput(Files.createDirectories(temp.resolve("other")))
    }

    @Test
    fun `an input folder cannot be removed`() =
        assertRefused { state.settingsState.removeInput(input.toString()) }

    @Test
    fun `the mode of an input cannot be changed`() =
        assertRefused { state.settingsState.setInputMode(input.toString(), InputMode.MOVE) }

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
        assertEquals(a, state.libraryPath)
    }

    @Test
    fun `the language can be chosen while a job waits and while one runs, and nothing else changes`() {
        configured()
        val folders = state.settingsState.settings

        queueJob()
        state.settingsState.setLanguage(Language.FRENCH)
        assertEquals("while a job waits", folders.withLanguage(Language.FRENCH), state.settingsState.settings)
        assertEquals("saved while a job waits", Language.FRENCH, store.stored.language)
        dispatcher.runAll()

        queueJob { state.settingsState.setLanguage(Language.ENGLISH) }
        dispatcher.runAll()
        assertEquals("while a job runs", folders.withLanguage(Language.ENGLISH), state.settingsState.settings)
        assertEquals(a, state.libraryPath)
    }

    @Test
    fun `the settings open again once the job is over`() {
        configured()
        queueJob()
        dispatcher.runAll()

        state.settingsState.chooseOutput(b)

        assertEquals(b, state.libraryPath)
    }

    @Test
    fun `stopping a waiting job opens the settings again`() {
        configured()
        queueJob()
        jobs.stop(jobs.entries.value.single().id)

        state.settingsState.chooseOutput(b)

        assertEquals(b, state.libraryPath)
    }

    private fun tickAndAsk() {
        state.settingsState.chooseOutput(a)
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

        state.settingsState.chooseOutput(b)
        state.toggleTrash()

        assertForgotten()
    }

    @Test
    fun `they do not come back with the first library`() {
        tickAndAsk()

        state.settingsState.chooseOutput(b)
        state.settingsState.chooseOutput(a)
        state.toggleTrash()

        assertForgotten()
    }

    @Test
    fun `the report of one library is not shown for another`() {
        tickAndAsk()
        state.toggleTrash()
        state.trash.toggleTab()
        state.trash.toggleTab()
        state.trash.restore(state.libraryHandle()!!)
        dispatcher.runAll()
        assertTrue(state.trash.report.isNotEmpty())

        state.settingsState.chooseOutput(b)
        state.toggleTrash()

        assertEquals(emptyList<String>(), state.trash.report)
    }

    @Test
    fun `choosing the same folder again keeps the ticks`() {
        tickAndAsk()

        state.settingsState.chooseOutput(a)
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
        state.trash.confirmDelete(state.libraryHandle()!!)

        assertStaysOnItsLibrary()
    }

    @Test
    fun `a Retry failed of a Trash run ends on the library still selected`() {
        tickAndAsk()
        state.toggleTrash()
        fs.failDelete = { IOException("locked") }
        state.trash.confirmDelete(state.libraryHandle()!!)
        dispatcher.runAll()
        fs.failDelete = { null }
        state.retry(history.runs().single())

        assertStaysOnItsLibrary()

        assertEquals(2, history.runs().size)
    }

    @Test
    fun `waiting conflicts are still asked about back in their library`() {
        tickAndAsk()
        Files.writeString(Files.createDirectories(a.resolve("2019")).resolve("IMG_001.jpg"), "library")
        state.toggleTrash()
        state.trash.restore(state.libraryHandle()!!)
        dispatcher.runAll()

        choose("b")
        assertEquals(0, state.trash.conflicts.size)
        choose("a")

        assertEquals(1, state.trash.conflicts.size)
    }
}
