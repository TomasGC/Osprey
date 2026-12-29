package app.osprey.actions.dates

import app.osprey.actions.MissingTool
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.media.CaptureRead
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.media.MediaDate
import app.osprey.media.MediaDateSource
import app.osprey.text.english
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val VIDEO = "VID_20200101_120000.mp4"
private const val OTHER_VIDEO = "clip_20200102.mp4"
private const val PHOTO = "IMG_20210504_100000.jpg"

/** Dates on a machine that cannot read the date of a video (#194). */
class DatesMissingToolTest {

    private val files = FakeFileSystemRepository()
    private val reader = FakeMediaMetadataReader()
    private val planner = DatesPlanner(files, reader)

    private fun video(name: String) {
        reader.setCaptureRead(files.addFile(files.root, name), CaptureRead.ToolMissing("ffprobe"))
    }

    @Test
    fun `the videos are left out and listed, the photo is planned`() {
        video(VIDEO)
        video(OTHER_VIDEO)
        files.addFile(files.root, PHOTO)

        val plan = planner.plan(files.root)

        assertEquals("ffprobe", plan.missingTool?.tool)
        assertEquals(setOf(VIDEO, OTHER_VIDEO), plan.missingTool?.files?.toSet())
        assertEquals(listOf(PHOTO), plan.fixes.map { it.name })
        assertEquals(emptyList<String>(), plan.unreadable.map { it.name })
        assertEquals(emptyList<String>(), plan.unfixable.map { it.name })
    }

    @Test
    fun `describe logs a line per video left out`() {
        video(VIDEO)
        val lines = mutableListOf<String>()

        planner.describe(planner.plan(files.root)) { lines.add(it.english()) }

        assertEquals(listOf("  NO FFPROBE $VIDEO"), lines)
    }

    @Test
    fun `the summary says how many videos were skipped and why`() {
        video(VIDEO)

        val one = datesSummary(planner.plan(files.root))
        video(OTHER_VIDEO)
        val two = datesSummary(planner.plan(files.root))

        assertEquals(true, one.english().endsWith("unreadable=0  1 video skipped (ffprobe not found)"))
        assertEquals(true, two.english().endsWith("unreadable=0  2 videos skipped (ffprobe not found)"))
    }

    @Test
    fun `a folder with no video says nothing of the tool`() {
        files.addFile(files.root, PHOTO)

        val plan = planner.plan(files.root)

        assertNull(plan.missingTool)
        assertEquals(true, datesSummary(plan).english().endsWith("unreadable=0"))
    }

    private fun found(entry: FileHandle) = reader.setCaptureDateTime(
        entry,
        MediaDate(LocalDateTime.of(2019, 6, 15, 12, 0), MediaDateSource.VIDEO_METADATA),
    )

    @Test
    fun `apply leaves the dates of a video left out as they were`() {
        video(VIDEO)
        files.addFile(files.root, PHOTO)
        val skipped = files.list(files.root).single { it.name == VIDEO }.handle
        val before = files.readTimestamps(skipped)

        planner.apply(planner.plan(files.root), ZoneOffset.UTC)

        assertEquals(before, files.readTimestamps(skipped))
    }

    @Test
    fun `a new scan plans the video once its date can be read`() {
        video(VIDEO)
        planner.plan(files.root)
        found(files.list(files.root).single().handle)

        val plan = planner.plan(files.root)

        assertEquals(listOf(VIDEO), plan.fixes.map { it.name })
        assertNull(plan.missingTool)
    }
}
