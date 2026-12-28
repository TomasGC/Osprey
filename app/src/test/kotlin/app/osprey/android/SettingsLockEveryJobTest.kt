package app.osprey.android

import app.osprey.actions.trash.ConflictChoice
import app.osprey.actions.visual.VisualDupeMember
import app.osprey.controllers.HeldDispatcher
import app.osprey.controllers.SimpleActionController
import app.osprey.controllers.VisualDupeGroupUi
import app.osprey.controllers.retry
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RunOrigin
import app.osprey.history.RunRecord
import app.osprey.history.RunRecorder
import app.osprey.history.RunState
import app.osprey.jobs.JobQueue
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.settings.FolderLocation
import app.osprey.settings.FolderSetting
import app.osprey.text.Message
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Every job the app can queue keeps the settings as they are until it is over (#172): the real controllers over an
 * in-memory file system and a queue that runs nothing until told to. A controller queueing anywhere else would fail.
 */
class SettingsLockEveryJobTest {

    private val memory = FakeFileSystemRepository()
    private val library = memory.addFolder(memory.root, "library")
    private val other = memory.addFolder(memory.root, "other")
    private val year = memory.addFolder(library, "2019")
    private val dispatcher = HeldDispatcher()
    private val history = InMemoryJobHistoryStore()
    private val jobs = JobQueue(CoroutineScope(dispatcher), RunRecorder(history))
    private val state = AndroidAppState(
        memory,
        FakeMediaMetadataReader(),
        MemorySettingsStore(),
        jobs,
        { mapOf("library" to library, "other" to other)[it.reference] },
        {},
        history,
    )

    @Before
    fun setUp() {
        val trash = listOf("Trash", "2019", "Dedupe").fold(library) { at, name -> memory.addFolder(at, name) }
        memory.addFile(trash, "IMG_001.jpg", "trashed".toByteArray())
        choose("library")
    }

    private fun choose(name: String) =
        state.settingsState.chooseOutput(FolderSetting(name, FolderLocation.of("primary", name), name))

    private fun root(): FileHandle = library

    private fun year(): FileHandle = year

    private fun chooseOther() {
        choose("other")
    }

    private fun takeTheName() {
        memory.addFile(year, "IMG_001.jpg", "in the library".toByteArray())
    }

    private fun run(kind: String) = RunRecord(
        id = 1,
        action = Message.Text(kind),
        state = RunState.Failed,
        queuedAt = Instant.EPOCH,
        files = listOf(FileRecord("gone.jpg", FileResult.Failed, "locked")),
        origin = RunOrigin(kind, state.libraryReference),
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
        assertEquals("while it waits", "library", state.libraryReference)
        dispatcher.runAll()
        chooseOther()

        assertEquals("once it is over", "other", state.libraryReference)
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
            .map { VisualDupeMember(memory.addFile(year, it, ByteArray(1)), it, 1) }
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
