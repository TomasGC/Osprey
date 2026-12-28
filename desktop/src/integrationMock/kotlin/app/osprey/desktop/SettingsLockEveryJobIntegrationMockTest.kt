package app.osprey.desktop

import app.osprey.actions.trash.ConflictChoice
import app.osprey.actions.visual.VisualDupeMember
import app.osprey.controllers.HeldDispatcher
import app.osprey.controllers.SimpleActionController
import app.osprey.controllers.VisualDupeGroupUi
import app.osprey.controllers.retry
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.testing.TimedTest
import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RunOrigin
import app.osprey.history.RunRecord
import app.osprey.history.RunRecorder
import app.osprey.history.RunState
import app.osprey.jobs.JobQueue
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.text.Message
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Every job the app can queue keeps the settings as they are until it is over (#172): the real controllers on real
 * files, over a queue that runs nothing until told to. A controller queueing anywhere else would fail here.
 */
class SettingsLockEveryJobIntegrationMockTest : TimedTest() {

    private val temp = Files.createTempDirectory("osprey-lock-every-job")
    private val library = temp.resolve("library")
    private val other = temp.resolve("other")
    private val dispatcher = HeldDispatcher()
    private val history = InMemoryJobHistoryStore()
    private val jobs = JobQueue(CoroutineScope(dispatcher), RunRecorder(history))
    private val state = AppState(
        DesktopFileSystemRepository(),
        FakeMediaMetadataReader(),
        FakeSettingsStore(),
        history,
        jobs,
    )

    @Before
    fun setUp() {
        Files.createDirectories(library.resolve("2019"))
        Files.createDirectories(other)
        val trash = Files.createDirectories(library.resolve("Trash/2019/Dedupe"))
        Files.writeString(trash.resolve("IMG_001.jpg"), "trashed")
        state.settingsState.chooseOutput(library)
    }

    @After
    fun tearDown() {
        temp.toFile().deleteRecursively()
    }

    private fun root() = PathHandle(library)

    private fun year() = PathHandle(library.resolve("2019"))

    private fun chooseOther() = state.settingsState.chooseOutput(other)

    private fun takeTheName() {
        Files.writeString(library.resolve("2019/IMG_001.jpg"), "in the library")
    }

    private fun run(kind: String) = RunRecord(
        id = 1,
        action = Message.Text(kind),
        state = RunState.Failed,
        queuedAt = Instant.EPOCH,
        files = listOf(FileRecord("gone.jpg", FileResult.Failed, "locked")),
        origin = RunOrigin(kind, state.libraryLabel),
    )

    /**
     * Asks for a job the way the screen does and asserts it is on the queue the lock watches: the output folder
     * cannot be changed until it is over, and can again afterwards.
     */
    private fun assertLocks(ask: () -> Unit) {
        dispatcher.runAll()
        val before = jobs.entries.value.size

        ask()
        assertEquals("one job queued", before + 1, jobs.entries.value.size)
        chooseOther()
        assertEquals("while it waits", library, state.libraryPath)
        dispatcher.runAll()
        chooseOther()

        assertEquals("once it is over", other, state.libraryPath)
    }

    private fun <P> assertScanLocks(action: SimpleActionController<P>) = assertLocks { action.onScan(year()) }

    private fun <P> assertApplyLocks(action: SimpleActionController<P>) {
        action.onScan(year())
        assertLocks { action.onApply(year()) }
    }

    private fun assertRetryLocks(kind: String) = assertLocks { state.retry(run(kind)) }

    @Test
    fun `a Reorg scan locks the settings`() = assertLocks { state.reorg.onScan(root()) }

    @Test
    fun `a Reorg apply locks the settings`() {
        state.reorg.onScan(root())
        assertLocks { state.reorg.onApply(root()) }
    }

    @Test
    fun `a Reorg retry locks the settings`() = assertRetryLocks("reorg")

    @Test
    fun `a Flatten scan locks the settings`() = assertScanLocks(state.flatten)

    @Test
    fun `a Flatten apply locks the settings`() = assertApplyLocks(state.flatten)

    @Test
    fun `a Flatten retry locks the settings`() = assertRetryLocks("flatten")

    @Test
    fun `a Rename scan locks the settings`() = assertScanLocks(state.rename)

    @Test
    fun `a Rename apply locks the settings`() = assertApplyLocks(state.rename)

    @Test
    fun `a Rename retry locks the settings`() = assertRetryLocks("rename")

    @Test
    fun `a Dedupe scan locks the settings`() = assertScanLocks(state.dedupe)

    @Test
    fun `a Dedupe apply locks the settings`() = assertApplyLocks(state.dedupe)

    @Test
    fun `a Dedupe retry locks the settings`() = assertRetryLocks("dedupe")

    @Test
    fun `a Dates scan locks the settings`() = assertScanLocks(state.dates)

    @Test
    fun `a Dates apply locks the settings`() = assertApplyLocks(state.dates)

    @Test
    fun `a Dates retry locks the settings`() = assertRetryLocks("dates")

    @Test
    fun `a Standardize scan locks the settings`() = assertScanLocks(state.standardize)

    @Test
    fun `a Standardize apply locks the settings`() = assertApplyLocks(state.standardize)

    @Test
    fun `a Standardize retry locks the settings`() = assertRetryLocks("standardize")

    @Test
    fun `a Visual Dupes scan locks the settings`() = assertLocks { state.visual.onScan(year()) }

    @Test
    fun `moving a Visual Dupes group locks the settings`() {
        val members = listOf("one.jpg", "two.jpg")
            .map { VisualDupeMember(PathHandle(library.resolve("2019").resolve(it)), it, 1) }
        val group = VisualDupeGroupUi(1, isBurst = false, members = members, initialKeep = setOf("one.jpg"))

        assertLocks { state.visual.moveUnchecked(year(), group) }
    }

    @Test
    fun `a Visual Dupes retry locks the settings`() = assertRetryLocks("visual-dupes")

    private fun tickTrash() {
        state.toggleTrash()
        state.trash.toggleTab()
    }

    @Test
    fun `a Trash delete locks the settings`() {
        tickTrash()
        assertLocks { state.trash.confirmDelete(root()) }
    }

    @Test
    fun `a Trash restore locks the settings`() {
        tickTrash()
        assertLocks { state.trash.restore(root()) }
    }

    @Test
    fun `applying a choice to all restore conflicts locks the settings`() {
        takeTheName()
        tickTrash()
        state.trash.restore(root())
        dispatcher.runAll()
        assertEquals(1, state.trash.conflicts.size)

        assertLocks { state.trash.resolveAll(root(), ConflictChoice.entries.first()) }
    }

    @Test
    fun `a Trash delete retry locks the settings`() = assertRetryLocks("trash-delete")

    @Test
    fun `a Trash restore retry locks the settings`() = assertRetryLocks("trash-restore")
}
