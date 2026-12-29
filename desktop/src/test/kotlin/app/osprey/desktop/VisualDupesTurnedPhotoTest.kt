package app.osprey.desktop

import app.osprey.controllers.immediateJobQueue
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.testing.TimedTest
import app.osprey.desktop.testing.toPng
import app.osprey.filesystem.FileHandle
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.media.CaptureRead
import app.osprey.media.MediaMetadataReader
import app.osprey.media.PixelBuffer
import app.osprey.text.english
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val WIDE = 300
private const val HIGH = 7
private const val SIDE = 32
private const val STEP = 1000

/** A photo whose turn was saved after the scan is still the one scanned: Visual Dupes moves it (#181). */
class VisualDupesTurnedPhotoTest : TimedTest() {

    /** Every file decodes to the same small picture, so any two images are visual duplicates. */
    private object SamePictureReader : MediaMetadataReader {
        override fun readCaptureDate(entry: FileHandle): CaptureRead = CaptureRead.Read(null)

        override fun decodeFrame(entry: FileHandle, maxSide: Int?): PixelBuffer =
            PixelBuffer(SIDE, SIDE, IntArray(SIDE * SIDE) { it * STEP })
    }

    private val library: Path = Files.createTempDirectory("osprey-turned-photo")
    private val year: Path = Files.createDirectory(library.resolve("2019"))
    private val history = InMemoryJobHistoryStore()
    private val state = AppState(
        DesktopFileSystemRepository(),
        SamePictureReader,
        FakeSettingsStore(),
        history,
        immediateJobQueue(history),
    )

    @After
    fun tearDown() {
        library.toFile().deleteRecursively()
    }

    // One bright line down the side: turned a quarter, the file compresses to another size.
    private fun photo(name: String): Path {
        val image = BufferedImage(WIDE, HIGH, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until HIGH) image.setRGB(0, y, -1)
        return Files.write(year.resolve(name), image.toPng())
    }

    @Test
    fun `moves a photo whose turn was saved since the scan`() {
        photo("a.png")
        val turned = photo("b.png")
        state.settingsState.chooseOutput(library)
        state.selectedYear = "2019"
        val yearDir = state.yearHandle()!!
        state.visual.onScan(yearDir)
        val group = state.visual.groupsIn(yearDir).single()
        val scanned = Files.size(turned)
        state.viewTurns.turn(PathHandle(turned), 1)
        state.viewTurns.save(PathHandle(turned), "b.png")
        assertNotEquals("the save changed the size", scanned, Files.size(turned))
        group.keep["a.png"] = true
        group.keep["b.png"] = false

        state.visual.moveUnchecked(yearDir, group)

        assertEquals("Moved 1", group.status.english())
        assertTrue(Files.exists(library.resolve("Trash/2019/VisualDupes/b.png")))
    }
}
