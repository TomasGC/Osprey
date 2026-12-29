package app.osprey.actions.standardize

import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FileEntry
import app.osprey.text.assertEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class StandardizeSummaryTest {

    private val handle = FakeFileSystemRepository().root

    private fun entry(name: String) = FileEntry(handle, name, isDirectory = false, sizeBytes = 1)

    @Test
    fun `the summary counts the renames and the files left out`() {
        val plan = StandardizePlan(emptyList(), listOf(entry("b.jpg")), listOf(entry("c.jpg"), entry("d.jpg")))

        assertEquals("count=0  unfixable=1  unreadable=2", standardizeSummary(plan))
    }
}
