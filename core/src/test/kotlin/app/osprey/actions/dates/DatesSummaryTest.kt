package app.osprey.actions.dates

import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FileEntry
import app.osprey.media.MediaDateSource
import app.osprey.text.assertEquals
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DatesSummaryTest {

    private val handle = FakeFileSystemRepository().root

    private fun fix(source: MediaDateSource) =
        DatesFix(handle, "a.jpg", LocalDateTime.of(2020, 1, 1, 0, 0), source)

    private fun entry(name: String) = FileEntry(handle, name, isDirectory = false, sizeBytes = 1)

    @Test
    fun `the summary counts fixes by source and the files left out`() {
        val plan = DatesPlan(
            fixes = MediaDateSource.entries.map(::fix),
            unfixable = listOf(entry("b.jpg")),
            unreadable = listOf(entry("c.jpg"), entry("d.jpg")),
        )

        assertEquals("count=3  fixed_meta=2  fixed_filename=1  unfixable=1  unreadable=2", datesSummary(plan))
    }
}
