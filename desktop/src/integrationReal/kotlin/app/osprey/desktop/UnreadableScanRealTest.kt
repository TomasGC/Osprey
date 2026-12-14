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
import app.osprey.media.MediaDate
import app.osprey.media.MediaMetadataReader
import app.osprey.settings.InputMode
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private val DAMAGED = listOf("a.jpg", "b.heic", "c.mp4")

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
    fun `damaged photos and videos that can be opened are not unreadable`() {
        DAMAGED.forEach { Files.writeString(camera.resolve(it), "not media") }
        val library = Files.createDirectory(root.resolve("library"))

        val dates = DatesPlanner(fs, reader).plan(PathHandle(camera))
        val standardize = StandardizePlanner(fs, reader).plan(PathHandle(camera))
        val reorg = ReorgPlanner(fs, reader)
            .plan(PathHandle(library), listOf(ReorgSource(PathHandle(camera), "Camera", InputMode.COPY)))

        assertEquals(DAMAGED.toSet(), dates.unfixable.map { it.name }.toSet())
        assertEquals(DAMAGED.toSet(), standardize.unfixable.map { it.name }.toSet())
        assertEquals(DAMAGED.map { "Camera/$it" }.toSet(), reorg.undated.toSet())
        assertEquals(emptyList<String>(), dates.unreadable.map { it.name })
        assertEquals(emptyList<String>(), standardize.unreadable.map { it.name })
        assertEquals(emptyList<String>(), reorg.unreadable)
    }

    @Test
    fun `a file removed after the listing is unreadable`() {
        val names = listOf("IMG_20210503_100000.jpg", "VID_20210503_100000.mp4")
        names.forEach { Files.writeString(camera.resolve(it), "not media") }
        val removing = object : MediaMetadataReader by reader {
            override fun captureDateTime(entry: FileHandle): MediaDate? {
                Files.deleteIfExists((entry as PathHandle).path)
                return reader.captureDateTime(entry)
            }
        }

        val plan = DatesPlanner(fs, removing).plan(PathHandle(camera))

        assertEquals(names.toSet(), plan.unreadable.map { it.name }.toSet())
        assertEquals(emptyList<String>(), plan.fixes.map { it.name })
    }
}
