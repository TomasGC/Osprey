package app.osprey.android

import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RunRecorder
import app.osprey.jobs.JobQueue
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.media.PixelBuffer
import app.osprey.settings.FolderLocation
import app.osprey.settings.FolderSetting
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

private const val WIDE = 300
private const val HIGH = 7
private const val CHANNELS = 3

/** A photo whose turn was saved after the scan is still the one scanned: Visual Dupes moves it (#181). */
class VisualDupesTurnedPhotoTest {

    private val fs = FakeFileSystemRepository()
    private val library = fs.addFolder(fs.root, "a")
    private val year = fs.addFolder(library, "2019")
    private val reader = FakeMediaMetadataReader()
    private val history = InMemoryJobHistoryStore()
    private val state = AndroidAppState(
        fs,
        reader,
        MemorySettingsStore(),
        JobQueue(CoroutineScope(Dispatchers.Unconfined), RunRecorder(history)),
        { library },
        {},
        history,
    )

    private fun names(folder: FileHandle) = fs.list(folder).map { it.name }

    private fun child(folder: FileHandle, name: String) = fs.list(folder).first { it.name == name }.handle

    /** An 8-bit RGB PNG with one bright column: turned a quarter, it compresses to another size. */
    private fun png(): ByteArray {
        val rows = ByteArrayOutputStream()
        DeflaterOutputStream(rows).use { out ->
            repeat(HIGH) {
                val row = ByteArray(1 + WIDE * CHANNELS)
                row.fill(-1, 1, 1 + CHANNELS)
                out.write(row)
            }
        }
        val header = ByteBuffer.allocate(13).putInt(WIDE).putInt(HIGH).put(byteArrayOf(8, 2, 0, 0, 0)).array()
        val signature = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
        return signature + chunk("IHDR", header) + chunk("IDAT", rows.toByteArray()) + chunk("IEND", ByteArray(0))
    }

    private fun chunk(type: String, data: ByteArray): ByteArray {
        val name = type.toByteArray()
        val crc = CRC32().apply {
            update(name)
            update(data)
        }.value.toInt()
        return ByteBuffer.allocate(12 + data.size).putInt(data.size).put(name).put(data).putInt(crc).array()
    }

    @Test
    fun `moves a photo whose turn was saved since the scan`() {
        val frame = PixelBuffer(1, 1, intArrayOf(0))
        val (_, turned) = listOf("a.png", "b.png").map { name ->
            fs.addFile(year, name, png()).also { reader.setFrame(it, frame) }
        }
        state.settingsState.chooseOutput(FolderSetting("a", FolderLocation.of("primary", "a"), "a"))
        state.selectedYear = "2019"
        val yearDir = state.yearHandle()!!
        state.visual.onScan(yearDir)
        val group = state.visual.groupsIn(yearDir).single()
        val scanned = fs.size(turned)
        state.viewTurns.turn(turned, 1)
        state.viewTurns.save(turned, "b.png")
        assertNotEquals("the save changed the size", scanned, fs.size(turned))
        group.keep["a.png"] = true
        group.keep["b.png"] = false

        state.visual.moveUnchecked(yearDir, group)

        assertEquals(listOf("a.png"), names(year))
        val trash = child(child(child(library, "Trash"), "2019"), "VisualDupes")
        assertEquals(listOf("b.png"), names(trash))
    }
}
