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
import app.osprey.media.ExifSamples
import app.osprey.media.MediaMetadataReader
import app.osprey.settings.InputMode
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private const val DAMAGED_VIDEO = "c.mp4"
private val DAMAGED = listOf("a.jpg", "b.heic", DAMAGED_VIDEO)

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
    fun `a damaged photo is unreadable, like a damaged video that ffprobe refuses`() {
        DAMAGED.forEach { Files.writeString(camera.resolve(it), "not media") }
        val library = Files.createDirectory(root.resolve("library"))

        val dates = DatesPlanner(fs, reader).plan(PathHandle(camera))
        val standardize = StandardizePlanner(fs, reader).plan(PathHandle(camera))
        val reorg = ReorgPlanner(fs, reader)
            .plan(PathHandle(library), listOf(ReorgSource(PathHandle(camera), "Camera", InputMode.COPY)))

        assertEquals(DAMAGED.toSet(), dates.unreadable.map { it.name }.toSet())
        assertEquals(DAMAGED.toSet(), standardize.unreadable.map { it.name }.toSet())
        assertEquals(DAMAGED.map { "Camera/$it" }.toSet(), reorg.unreadable.toSet())
    }

    @Test
    fun `Apply leaves a photo with damaged Exif untouched and dates the healthy one from its name`() {
        val exif = ExifSamples.tiff(original = "2015:03:04 05:06:07", modified = "2023:08:09 10:11:12")
        val damaged = mapOf(
            "IMG_20200101_120000.jpg" to ExifSamples.jpeg(ExifSamples.withGarbledHeader(exif)),
            "IMG_20200102_120000.jpg" to ExifSamples.jpeg(ExifSamples.withUnreachableExifIfd(exif)),
        )
        damaged.forEach { (name, bytes) -> Files.write(camera.resolve(name), bytes) }
        Files.write(camera.resolve("IMG_20200103_120000.jpg"), ExifSamples.jpeg())
        val before = damaged.keys.associateWith { Files.getLastModifiedTime(camera.resolve(it)) }
        val library = Files.createDirectory(root.resolve("library"))
        val dates = DatesPlanner(fs, reader)
        val standardize = StandardizePlanner(fs, reader)
        val reorg = ReorgPlanner(fs, reader)

        dates.apply(dates.plan(PathHandle(camera)))
        reorg.apply(
            reorg.plan(PathHandle(library), listOf(ReorgSource(PathHandle(camera), "Camera", InputMode.COPY))),
            PathHandle(library),
        )
        standardize.apply(standardize.plan(PathHandle(camera)))

        assertEquals(damaged.keys + "IMG_2020-01-03_12-00-00.jpg", names(camera))
        damaged.forEach { (name, bytes) ->
            assertArrayEquals(bytes, Files.readAllBytes(camera.resolve(name)))
            assertEquals(before.getValue(name), Files.getLastModifiedTime(camera.resolve(name)))
        }
        assertEquals(setOf("2020"), names(library))
        assertEquals(setOf("IMG_20200103_120000.jpg"), names(library.resolve("2020")))
    }

    private fun names(folder: Path): Set<String> = folder.toFile().list().orEmpty().toSet()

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
