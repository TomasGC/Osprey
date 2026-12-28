package app.osprey.actions.trash

import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.jobs.JobProgress
import app.osprey.jobs.RecordingJobControl
import app.osprey.text.assertEquals
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val YEAR = "2019"

/** Settling conflicts as a job (#167): one report and one record per file, a stop between two, and its outcome. */
class TrashResolveRunTest {

    private val lib = TrashTestLibrary()
    private val restorer = TrashRestorer(lib.fs)

    private fun conflicts(vararg names: String): List<RestoreConflict> {
        val entries = names.map {
            lib.library(YEAR, it, "library".toByteArray())
            lib.trash(YEAR, TrashAction.DEDUPE, it, "trash".toByteArray())
        }
        return restorer.plan(lib.root, entries).conflicts
    }

    private fun label(name: String) = "Trash/$YEAR/Dedupe/$name"

    private fun settle(
        conflicts: List<RestoreConflict>,
        choice: ConflictChoice,
        control: RecordingJobControl = RecordingJobControl(),
    ) = restorer.resolveAll(lib.root, conflicts, choice, control)

    @Test
    fun `reports each file before settling it`() {
        val control = RecordingJobControl()

        settle(conflicts("a.jpg", "b.jpg"), ConflictChoice.BOTH, control)

        assertEquals(
            listOf(JobProgress(0, 2, label("a.jpg")), JobProgress(1, 2, label("b.jpg"))),
            control.reports,
        )
    }

    @Test
    fun `a stop leaves the files not reached as they were`() {
        val result = settle(
            conflicts("a.jpg", "b.jpg", "c.jpg"),
            ConflictChoice.TRASH_COPY,
            RecordingJobControl(stopAfterReports = 1),
        )

        assertEquals(1, result.settled)
        assertEquals(2, result.notHandled)
        assertTrue(result.cancelled)
        assertEquals(setOf("b.jpg", "c.jpg"), lib.namesIn("Trash", YEAR, "Dedupe"))
        assertEquals(setOf("a.jpg"), lib.namesIn("Trash", YEAR, "Replaced"))
        assertEquals(setOf("a.jpg", "b.jpg", "c.jpg"), lib.namesIn(YEAR))
    }

    @Test
    fun `a run that reaches every file is not cancelled and counts the folders it emptied`() {
        val result = settle(conflicts("a.jpg"), ConflictChoice.BOTH)

        assertEquals(TrashResolveResult(settled = 1, failures = emptyList(), prunedFolders = 2), result)
        assertFalse(result.cancelled)
    }

    @Test
    fun `each choice records what it did with the file`() {
        val expected = mapOf(
            ConflictChoice.TRASH_COPY to
                FileRecord(label("trash.jpg"), FileResult.Done, "restored; the library file went to Replaced"),
            ConflictChoice.BOTH to
                FileRecord(label("both.jpg"), FileResult.Done, "restored as both__dup1.jpg"),
            ConflictChoice.LIBRARY_COPY to
                FileRecord(label("library.jpg"), FileResult.Skipped, "kept the library copy; still in the Trash"),
        )
        val names = mapOf(
            ConflictChoice.TRASH_COPY to "trash.jpg",
            ConflictChoice.BOTH to "both.jpg",
            ConflictChoice.LIBRARY_COPY to "library.jpg",
        )

        for (choice in ConflictChoice.entries) {
            val control = RecordingJobControl()

            val result = settle(conflicts(names.getValue(choice)), choice, control)

            assertEquals("$choice", listOf(expected.getValue(choice)), control.files)
            assertEquals("$choice", 1, result.settled)
        }
    }

    @Test
    fun `a Trash file gone since the question fails and the next one is settled`() {
        val conflicts = conflicts("a.jpg", "b.jpg")
        lib.fs.delete(conflicts[0].entry.handle)
        val control = RecordingJobControl()

        val result = settle(conflicts, ConflictChoice.BOTH, control)

        assertEquals(1, result.settled)
        assertEquals(listOf(FileResult.Failed, FileResult.Done), control.files.map { it.result })
        assertEquals("not in the Trash any more", control.files[0].message)
    }

    @Test
    fun `a library file gone since the question fails Keep Trash copy and the file stays in the Trash`() {
        val conflicts = conflicts("a.jpg")
        // What a real file system throws for a file that is not there; the fake throws something else.
        val faulty = FaultyFileSystemRepository(lib.fs)
        faulty.failMove = { if (it == conflicts.single().existing.handle) IOException("no such file") else null }

        val result = TrashRestorer(faulty).resolveAll(lib.root, conflicts, ConflictChoice.TRASH_COPY)

        assertEquals(listOf(label("a.jpg")), result.failures.map { it.label })
        assertEquals(setOf("a.jpg"), lib.namesIn("Trash", YEAR, "Dedupe"))
    }

    @Test
    fun `a library file gone since the question lets Keep both restore under the plain name`() {
        val conflicts = conflicts("a.jpg")
        lib.fs.delete(conflicts.single().existing.handle)
        val control = RecordingJobControl()

        settle(conflicts, ConflictChoice.BOTH, control)

        assertEquals(setOf("a.jpg"), lib.namesIn(YEAR))
        assertEquals("restored as a.jpg", control.files.single().message)
    }

    @Test
    fun `the outcome of a full run says what was settled and what failed`() {
        val failure = TrashFailure(label("b.jpg"), "locked")

        val outcome = resolveOutcome(TrashResolveResult(settled = 1, failures = listOf(failure), prunedFolders = 0))

        assertEquals("Trash: 1 settled, 1 failed", outcome.summary)
        assertEquals(1, outcome.failures)
        assertFalse(outcome.stopped)
        assertEquals(
            listOf(
                "  SETTLED 1, failed 1, empty folders removed 0",
                "  FAILED ${label("b.jpg")}: locked (still in the Trash)",
            ),
            outcome.lines,
        )
    }

    @Test
    fun `the outcome of a stopped run says how many files it never reached`() {
        val outcome = resolveOutcome(TrashResolveResult(120, emptyList(), prunedFolders = 0, notHandled = 180))

        assertEquals("Trash: 120 settled, 0 failed (stopped)", outcome.summary)
        assertTrue(outcome.stopped)
        assertEquals(
            listOf(
                "  SETTLED 120, failed 0, empty folders removed 0",
                "  STOPPED before the end, as asked: 180 not handled, still in the Trash",
            ),
            outcome.lines,
        )
    }
}
