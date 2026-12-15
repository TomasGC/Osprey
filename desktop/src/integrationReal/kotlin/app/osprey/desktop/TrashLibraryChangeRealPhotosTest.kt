package app.osprey.desktop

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
import kotlinx.coroutines.CoroutineScope
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

private const val TRASHED = "Trash/2019/Dedupe/IMG_001.jpg"

/** Two libraries holding different real photos at the same path of their Trash, around a change of output (#172). */
class TrashLibraryChangeRealPhotosTest : TimedTest() {

    private lateinit var root: Path
    private lateinit var photos: List<Path>
    private val first get() = root.resolve("first")
    private val second get() = root.resolve("second")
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
        photos = Photos.jpeg(Photos.need()).take(2)
        root = Files.createTempDirectory("osprey-library-change-real-photos")
        listOf(first, second).zip(photos).forEach { (library, photo) ->
            Files.createDirectories(library.resolve(TRASHED).parent)
            Files.copy(photo, library.resolve(TRASHED))
        }
        state.settingsState.chooseOutput(first)
        state.toggleTrash()
        state.trash.toggleTab()
    }

    @After
    fun tearDown() {
        if (::root.isInitialized) root.toFile().deleteRecursively()
    }

    private fun delete() {
        state.trash.requestDelete()
        state.trash.confirmDelete(state.libraryHandle()!!)
    }

    private fun assertKept(library: Path, photo: Path) =
        assertArrayEquals(Files.readAllBytes(photo), Files.readAllBytes(library.resolve(TRASHED)))

    @Test
    fun `a tick made in one library deletes nothing in the next`() {
        state.showsTrash = false
        state.settingsState.chooseOutput(second)
        state.toggleTrash()

        delete()
        dispatcher.runAll()

        assertKept(first, photos[0])
        assertKept(second, photos[1])
        assertEquals(emptyList<Any>(), history.runs())
    }

    @Test
    fun `a delete runs on the library it was asked in, which cannot be left meanwhile`() {
        delete()

        state.settingsState.chooseOutput(second)
        dispatcher.runAll()

        assertEquals(first, state.libraryPath)
        assertFalse(Files.exists(first.resolve(TRASHED)))
        assertKept(second, photos[1])
    }
}
