package app.osprey.jobs

import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import org.junit.Assert.assertEquals
import org.junit.Test

class UnreadableTest {

    private val control = RecordingJobControl()

    private fun failed(name: String) = FileRecord(name, FileResult.Failed, "could not be read")

    @Test
    fun `each unreadable file is recorded as failed, in name order`() {
        control.recordUnreadable(listOf("b.jpg", "a.jpg"))

        assertEquals(listOf(failed("a.jpg"), failed("b.jpg")), control.files)
    }

    @Test
    fun `a retry says which failed files are still unreadable and which are gone`() {
        control.recordRetryGaps(
            failed = setOf("locked.jpg", "gone.jpg", "planned.jpg"),
            planned = listOf("planned.jpg"),
            unreadable = listOf("locked.jpg", "other.jpg"),
        )

        assertEquals(
            listOf(
                FileRecord("gone.jpg", FileResult.Skipped, "no longer there or already handled"),
                failed("locked.jpg"),
            ),
            control.files,
        )
    }
}
