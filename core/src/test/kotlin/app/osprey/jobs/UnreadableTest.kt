package app.osprey.jobs

import app.osprey.actions.MissingTool
import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.text.assertEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class UnreadableTest {

    private val control = RecordingJobControl()

    private fun noTool(name: String) = FileRecord(name, FileResult.Failed, "ffprobe not found")

    private fun failed(name: String) = FileRecord(name, FileResult.Failed, "could not be read")

    @Test
    fun `each unreadable file is recorded as failed, in name order`() {
        control.recordNotRead(listOf("b.jpg", "a.jpg"))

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

    @Test
    fun `videos left out for want of a tool are recorded after the unreadable files, and all are counted`() {
        val count = control.recordNotRead(listOf("z.jpg"), MissingTool("ffprobe", listOf("b.mp4", "a.mp4")))

        assertEquals(listOf(failed("z.jpg"), noTool("a.mp4"), noTool("b.mp4")), control.files)
        assertEquals(3, count)
    }

    @Test
    fun `a retry records a failed video still waiting for the tool as failed, not as gone`() {
        control.recordRetryGaps(
            failed = setOf("waiting.mp4"),
            planned = emptyList(),
            unreadable = emptyList(),
            missing = MissingTool("ffprobe", listOf("waiting.mp4", "other.mp4")),
        )

        assertEquals(listOf(noTool("waiting.mp4")), control.files)
    }
}
