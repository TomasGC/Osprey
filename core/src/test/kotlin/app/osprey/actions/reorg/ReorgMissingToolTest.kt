package app.osprey.actions.reorg

import app.osprey.text.english
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.media.CaptureRead
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.media.MediaDate
import app.osprey.media.MediaDateSource
import app.osprey.settings.InputMode
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val VIDEO = "VID_20200101_120000.mp4"
private const val PHOTO = "IMG_20190101_000000.jpg"

/** Reorg on a machine that cannot read the date of a video (#194). */
class ReorgMissingToolTest {

    private val files = FakeFileSystemRepository()
    private val reader = FakeMediaMetadataReader()
    private val planner = ReorgPlanner(files, reader)
    private val output = files.addFolder(files.root, "Library")
    private val camera = files.addFolder(files.root, "Camera")

    private fun video(parent: FileHandle) {
        val entry = files.addFile(parent, VIDEO, VIDEO.toByteArray())
        reader.setCaptureRead(entry, CaptureRead.ToolMissing("ffprobe"))
    }

    private fun source(mode: InputMode) = listOf(ReorgSource(camera, "Camera", mode))

    @Test
    fun `an input video is left out in either mode, the photo is planned`() {
        video(camera)
        files.addFile(camera, PHOTO)

        InputMode.entries.forEach { mode ->
            val plan = planner.plan(output, source(mode))

            assertEquals("ffprobe", plan.missingTool?.tool)
            assertEquals(listOf("Camera/$VIDEO"), plan.missingTool?.files)
            assertEquals(listOf("Camera/$PHOTO"), plan.items.map { it.label })
            assertEquals(emptyList<String>(), plan.undated)
        }
    }

    @Test
    fun `a misfiled library video is not refiled`() {
        video(files.addFolder(output, "2018"))

        val plan = planner.plan(output, emptyList())

        assertEquals(listOf("2018/$VIDEO"), plan.missingTool?.files)
        assertEquals(emptyList<ReorgItem>(), plan.items)
    }

    @Test
    fun `describe and the summary say the videos were skipped`() {
        video(camera)
        val plan = planner.plan(output, source(InputMode.COPY))
        val lines = mutableListOf<String>()

        planner.describe(plan) { lines.add(it.english()) }

        assertEquals(listOf("  NO FFPROBE Camera/$VIDEO"), lines)
        assertTrue(reorgSummary(plan).english().endsWith("unreachable=0  1 video skipped (ffprobe not found)"))
    }

    @Test
    fun `a scan with no video says nothing of the tool`() {
        files.addFile(camera, PHOTO)

        val plan = planner.plan(output, source(InputMode.COPY))

        assertNull(plan.missingTool)
        assertTrue(reorgSummary(plan).english().endsWith("unreachable=0"))
    }

    private fun found(entry: FileHandle) = reader.setCaptureDateTime(
        entry,
        MediaDate(LocalDateTime.of(2019, 6, 15, 12, 0), MediaDateSource.VIDEO_METADATA),
    )

    private fun names(folder: FileHandle) = files.list(folder).map { it.name }

    @Test
    fun `apply leaves a video left out in its input, even for a Move`() {
        video(camera)
        files.addFile(camera, PHOTO)

        planner.apply(planner.plan(output, source(InputMode.MOVE)), output)

        assertEquals(listOf(VIDEO), names(camera))
    }

    @Test
    fun `a video left out is not offered as a duplicate of a library file`() {
        found(files.addFile(files.addFolder(output, "2019"), VIDEO, VIDEO.toByteArray()))
        video(camera)

        val plan = planner.plan(output, source(InputMode.MOVE))

        assertEquals(emptyList<ReorgDuplicate>(), plan.duplicates)
        assertEquals(emptyList<String>(), plan.alreadyInOutput)
    }

    @Test
    fun `a new scan plans the video once its date can be read`() {
        video(camera)
        planner.plan(output, source(InputMode.COPY))
        found(files.list(camera).single().handle)

        val plan = planner.plan(output, source(InputMode.COPY))

        assertEquals(listOf("Camera/$VIDEO"), plan.items.map { it.label })
        assertNull(plan.missingTool)
    }
}
