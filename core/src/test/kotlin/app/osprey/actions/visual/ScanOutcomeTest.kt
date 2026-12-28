package app.osprey.actions.visual

import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.history.FileRecord
import app.osprey.history.FileResult
import app.osprey.jobs.RecordingJobControl
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.media.MediaMetadataReader
import app.osprey.media.OrientationSource
import app.osprey.media.UprightMediaMetadataReader
import app.osprey.media.ExifOrientation
import app.osprey.text.Message
import app.osprey.text.assertEquals
import app.osprey.text.english
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScanOutcomeTest {

    private val control = RecordingJobControl()

    private fun plan(vararg unreadable: String, groups: Int = 0): VisualDupePlan {
        val fs = FakeFileSystemRepository()
        val member = VisualDupeMember(fs.addFile(fs.root, "m.jpg"), "m.jpg", 1)
        return VisualDupePlan(List(groups) { listOf(member, member) }, unreadable.toList())
    }

    @Test
    fun `a scan that read every file says its groups, records nothing and asks for no tool`() {
        val outcome = control.scanOutcome(Message.Text("Visual Dupes 2019 scan"),
            plan(groups = 3)) { error("not asked") }

        assertEquals("Visual Dupes 2019 scan: 3 groups", outcome.summary.english())
        assertEquals(0, outcome.failures)
        assertEquals(emptyList<FileRecord>(), control.files)
    }

    @Test
    fun `each file that could not be read is recorded as failed and counted`() {
        val outcome = control.scanOutcome(Message.Text("Scan"), plan("a.jpg", "b.heic", groups = 1)) { null }

        assertEquals("Scan: 1 groups, 2 files could not be read", outcome.summary.english())
        assertEquals(2, outcome.failures)
        assertEquals(
            listOf("a.jpg", "b.heic").map { FileRecord(it, FileResult.Failed, "could not be read") },
            control.files,
        )
    }

    @Test
    fun `one file is said in the singular`() {
        val outcome = control.scanOutcome(Message.Text("Scan"), plan("a.jpg")) { null }

        assertEquals("Scan: 0 groups, 1 file could not be read", outcome.summary.english())
    }

    @Test
    fun `a missing tool is named in the summary and is the reason recorded`() {
        val outcome = control.scanOutcome(Message.Text("Scan"), plan("a.heic")) { "ffmpeg or ffprobe" }

        assertEquals(
            "Scan: 0 groups, 1 file could not be read (ffmpeg or ffprobe not found)",
            outcome.summary.english(),
        )
        assertEquals(listOf("ffmpeg or ffprobe not found"), control.files.map { it.message.english() })
    }

    @Test
    fun `a reader lacks no tool unless it says so, and the upright reader passes the answer on`() {
        assertNull(FakeMediaMetadataReader().missingTool())
        val lacking = object : MediaMetadataReader by FakeMediaMetadataReader() {
            override fun missingTool() = "no decoder"
        }
        val upright = UprightMediaMetadataReader(lacking, object : OrientationSource {
            override fun orientationOf(entry: app.osprey.filesystem.FileHandle) = ExifOrientation.NORMAL
        })

        assertEquals("no decoder", upright.missingTool())
    }
}
