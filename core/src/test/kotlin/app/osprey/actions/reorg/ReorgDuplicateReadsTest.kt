package app.osprey.actions.reorg

import app.osprey.filesystem.CountingFileSystemRepository
import app.osprey.filesystem.FileAlreadyExistsException
import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.jobs.RecordingJobControl
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

private const val YEAR = 2018

/** Setting duplicates aside reads each year's Trash once for a run (#163), and still never overwrites. */
class ReorgDuplicateReadsTest {

    /** The folder reads of trashing one side of [perYear] pairs in each of [years]. */
    private fun listsToTrash(perYear: Int, years: List<Int>, keepInput: Boolean): Int {
        val case = DuplicateCase()
        years.forEach { year -> repeat(perYear) { case.pair(year, "p$it.jpg") } }
        val plan = case.plan()
        val counting = CountingFileSystemRepository(case.fs)

        val result = case.settle(plan, counting, keepInput)

        assertEquals(perYear * years.size, result.trashed)
        return counting.lists
    }

    @Test
    fun `library duplicates of one year read the Trash once`() {
        assertEquals(listsToTrash(1, listOf(YEAR), true), listsToTrash(3, listOf(YEAR), true))
    }

    @Test
    fun `input duplicates of one year read no folder for each file`() {
        assertEquals(listsToTrash(1, listOf(YEAR), false), listsToTrash(3, listOf(YEAR), false))
    }

    @Test
    fun `duplicates of two years read each year's Trash once`() {
        val years = listOf(YEAR, YEAR + 1)

        assertEquals(listsToTrash(1, years, true), listsToTrash(3, years, true))
    }

    @Test
    fun `two files of one name read the Trash once`() {
        val case = DuplicateCase()
        case.pair(YEAR, "p0.jpg")
        val plan = case.plan()
        val counting = CountingFileSystemRepository(case.fs)

        val result = case.settle(plan, counting, keepInput = false, keepLibrary = false)

        assertEquals(2, result.trashed)
        assertEquals(setOf("p0.jpg", "p0__dup1.jpg"), case.trashNames(YEAR))
        assertEquals(listsToTrash(1, listOf(YEAR), true), counting.lists)
    }

    @Test
    fun `a name another app takes during the run is not overwritten`() {
        assertIntruderSurvives(keepInput = true) { it }
    }

    @Test
    fun `a name another app takes in another case is not overwritten`() {
        assertIntruderSurvives(keepInput = true) { it.uppercase() }
    }

    @Test
    fun `a name another app takes during the run is not overwritten by a copy`() {
        assertIntruderSurvives(keepInput = false) { it }
    }

    /**
     * On a file system that ignores case, once the first of two files is set aside another app drops the other one's
     * name, as [spelled], into the Trash.
     */
    private fun assertIntruderSurvives(keepInput: Boolean, spelled: (String) -> String) {
        val case = DuplicateCase(ignoreCase = true)
        val names = setOf("p0.jpg", "p1.jpg")
        names.forEach { case.pair(YEAR, it) }
        val plan = case.plan()
        var first = ""
        var waiting = ""
        val control = RecordingJobControl(
            onRecord = {
                if (waiting.isEmpty()) {
                    first = case.trashNames(YEAR).single()
                    waiting = (names - first).single()
                    case.intrude(YEAR, spelled(waiting))
                }
            },
        )

        val result = case.settle(plan, case.fs, keepInput, control)

        assertEquals(2, result.trashed)
        val suffixed = waiting.removeSuffix(".jpg") + "__dup1.jpg"
        assertEquals(setOf(first, spelled(waiting), suffixed), case.trashNames(YEAR))
        assertEquals(DuplicateCase.ANOTHER_APP, case.trashText(YEAR, spelled(waiting)))
    }

    @Test
    fun `after the Trash folder is deleted one file fails and the next gets a new folder`() {
        val case = DuplicateCase()
        repeat(3) { case.pair(YEAR, "p$it.jpg") }
        val plan = case.plan()
        val faulty = FaultyFileSystemRepository(case.fs)
        var moves = 0
        faulty.failMove = {
            if (++moves == 2) {
                case.deleteTrashFolder(YEAR)
                IOException("folder is gone")
            } else {
                null
            }
        }

        val result = case.settle(plan, faulty, keepInput = true)

        assertEquals(2, result.trashed)
        assertEquals("folder is gone", result.failures.single().reason)
        assertEquals(1, case.trashNames(YEAR).size)
    }

    @Test
    fun `a name refused twice fails that file and moves on`() {
        val case = DuplicateCase()
        repeat(2) { case.pair(YEAR, "p$it.jpg") }
        val plan = case.plan()
        val faulty = FaultyFileSystemRepository(case.fs)
        var moves = 0
        faulty.failMove = { if (++moves <= 2) FileAlreadyExistsException("taken") else null }

        val result = case.settle(plan, faulty, keepInput = true)

        assertEquals(1, result.trashed)
        assertEquals(listOf("taken"), result.failures.map { it.reason })
        assertEquals(3, moves)
    }
}
