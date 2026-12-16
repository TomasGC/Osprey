package app.osprey.desktop

import app.osprey.actions.dates.DatesPlanner
import app.osprey.actions.reorg.ReorgPlanner
import app.osprey.actions.reorg.ReorgSource
import app.osprey.actions.standardize.StandardizePlanner
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.media.uprightDesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import app.osprey.filesystem.FileHandle
import app.osprey.media.CaptureRead
import app.osprey.media.MediaMetadataReader
import app.osprey.settings.InputMode
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private const val DAMAGED_VIDEO = "c.mp4"
private val DAMAGED_PHOTOS = listOf("a.jpg", "b.heic")
private val DAMAGED = DAMAGED_PHOTOS + DAMAGED_VIDEO

/** Where "cannot be read" stops, on a real disk with the real readers (#192). */
class UnreadableScanRealTest : TimedTest() {

    private lateinit var root: Path
    private lateinit var camera: Path
    private val fs = DesktopFileSystemRepository()
    private val reader = uprightDesktopMediaMetadataReader()

    @Before
    fun setUp() {
        root = Files.createTempDirectory("osprey-unreadable-scan")
        camera = Files.createDirectory(root.resolve("Camera"))
    }

    @After
    fun tearDown() {
        root.toFile().deleteRecursively()
    }

    @Test
    fun `a damaged photo that opens has no date, a damaged video that ffprobe refuses is unreadable`() {
        DAMAGED.forEach { Files.writeString(camera.resolve(it), "not media") }
        val library = Files.createDirectory(root.resolve("library"))

        val dates = DatesPlanner(fs, reader).plan(PathHandle(camera))
        val standardize = StandardizePlanner(fs, reader).plan(PathHandle(camera))
        val reorg = ReorgPlanner(fs, reader)
            .plan(PathHandle(library), listOf(ReorgSource(PathHandle(camera), "Camera", InputMode.COPY)))

        assertEquals(DAMAGED_PHOTOS.toSet(), dates.unfixable.map { it.name }.toSet())
        assertEquals(DAMAGED_PHOTOS.toSet(), standardize.unfixable.map { it.name }.toSet())
        assertEquals(DAMAGED_PHOTOS.map { "Camera/$it" }.toSet(), reorg.undated.toSet())
        assertEquals(listOf(DAMAGED_VIDEO), dates.unreadable.map { it.name })
        assertEquals(listOf(DAMAGED_VIDEO), standardize.unreadable.map { it.name })
        assertEquals(listOf("Camera/$DAMAGED_VIDEO"), reorg.unreadable)
    }

    @Test
    fun `a file removed after the listing is unreadable`() {
        val names = listOf("IMG_20210503_100000.jpg", "VID_20210503_100000.mp4")
        names.forEach { Files.writeString(camera.resolve(it), "not media") }
        val removing = object : MediaMetadataReader by reader {
            override fun readCaptureDate(entry: FileHandle): CaptureRead {
                Files.deleteIfExists((entry as PathHandle).path)
                return reader.readCaptureDate(entry)
            }
        }

        val plan = DatesPlanner(fs, removing).plan(PathHandle(camera))

        assertEquals(names.toSet(), plan.unreadable.map { it.name }.toSet())
        assertEquals(emptyList<String>(), plan.fixes.map { it.name })
    }
}
