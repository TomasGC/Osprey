package app.osprey.actions.reorg

import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.text.assertEquals
import app.osprey.text.english
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReorgReportTest {

    private val handle = FakeFileSystemRepository().root

    private fun item(operation: ReorgOperation) = ReorgItem(handle, "x", 1, operation, 2018, "x.jpg", "")

    @Test
    fun `summary counts each operation and each kind of skipped file`() {
        val plan = ReorgPlan(
            items = listOf(
                item(ReorgOperation.COPY), item(ReorgOperation.COPY), item(ReorgOperation.MOVE),
                item(ReorgOperation.REFILE),
            ),
            alreadyInOutput = listOf("a"),
            duplicates = emptyList(),
            undated = listOf("b", "c"),
            unreachable = listOf("d"),
            unreadable = listOf("e"),
        )

        assertEquals(
            "count=4  copy=2  move=1  refile=1  already_in_output=1  duplicates=0  " +
                "undated=2  unreadable=1  unreachable=1",
            reorgSummary(plan),
        )
    }

    @Test
    fun `result lines list each failure with its reason`() {
        val result = ReorgResult(1, 2, 3, 4, listOf(ReorgFailure("Camera/a.jpg", "locked")), cancelled = false)

        val lines = reorgResultLines(result).map { it.english() }

        assertEquals("  APPLIED copied=1 moved=2 refiled=3 trashed=4 failed=1", lines.first())
        assertTrue(lines.contains("  FAILED Camera/a.jpg: locked (source kept)"))
    }

    @Test
    fun `result lines say when the run was stopped early`() {
        val lines = reorgResultLines(ReorgResult(0, 0, 0, 0, emptyList(), cancelled = true)).map { it.english() }

        assertTrue(lines.any { it.contains("STOPPED") })
    }

    @Test
    fun `summary counts the duplicate pairs`() {
        val side = DuplicateSide(handle, "x", "x.jpg", 1, null, "2018")
        val plan = ReorgPlan(
            emptyList(),
            emptyList(),
            listOf(ReorgDuplicate("Camera", side, side)),
            emptyList(),
            emptyList(),
        )

        assertTrue(reorgSummary(plan).english().contains("duplicates=1"))
    }
}
