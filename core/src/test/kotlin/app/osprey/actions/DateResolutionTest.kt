package app.osprey.actions

import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.media.CaptureRead
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.media.MediaDate
import app.osprey.media.MediaDateSource
import java.io.IOException
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

private const val NAMED = "IMG_20210503_100000.jpg"
private const val UNNAMED = "scan.jpg"
private val NAME_TIME: LocalDateTime = LocalDateTime.of(2021, 5, 3, 10, 0, 0)

class DateResolutionTest {

    private val files = FakeFileSystemRepository()
    private val fs = FaultyFileSystemRepository(files)
    private val reader = FakeMediaMetadataReader()

    private fun add(name: String, size: Int = 1): FileHandle = files.addFile(files.root, name, ByteArray(size))

    private fun resolve(entry: FileHandle, repository: FileSystemRepository = fs): DateResolution =
        resolveDate(repository, entry, files.name(entry), reader)

    @Test
    fun `a file that cannot be read is unreadable even with a date in its name`() {
        fs.failRead = { IOException("gone") }

        assertEquals(DateResolution.Unreadable, resolve(add(NAMED)))
    }

    @Test
    fun `a refused file without a date in its name is unreadable`() {
        fs.failRead = { SecurityException("denied") }

        assertEquals(DateResolution.Unreadable, resolve(add(UNNAMED)))
    }

    @Test
    fun `a readable file with no date is undated`() {
        assertEquals(DateResolution.Undated, resolve(add(UNNAMED)))
    }

    @Test
    fun `a readable file is dated from its name`() {
        val expected = DateResolution.Dated(MediaDate(NAME_TIME, MediaDateSource.FILENAME))

        assertEquals(expected, resolve(add(NAMED)))
    }

    @Test
    fun `an empty file is not unreadable`() {
        assertEquals(DateResolution.Undated, resolve(add(UNNAMED, size = 0)))
    }

    @Test
    fun `a file dated from inside is not read again`() {
        val entry = add(UNNAMED)
        val inside = MediaDate(NAME_TIME, MediaDateSource.EXIF)
        reader.setCaptureDateTime(entry, inside)
        fs.failRead = { IOException("gone") }

        assertEquals(DateResolution.Dated(inside), resolve(entry))
    }

    @Test
    fun `a video whose date could not be read is unreadable, whatever its name`() {
        val entry = add(NAMED)
        reader.setCaptureRead(entry, CaptureRead.Failed)

        assertEquals(DateResolution.Unreadable, resolve(entry))
    }

    @Test
    fun `without the tool nothing is taken from the name`() {
        val entry = add(NAMED)
        reader.setCaptureRead(entry, CaptureRead.ToolMissing("ffprobe"))

        assertEquals(DateResolution.ToolMissing("ffprobe"), resolve(entry))
    }

    @Test
    fun `a file that cannot be read is unreadable rather than waiting for the tool`() {
        val entry = add(NAMED)
        reader.setCaptureRead(entry, CaptureRead.ToolMissing("ffprobe"))
        fs.failRead = { IOException("gone") }

        assertEquals(DateResolution.Unreadable, resolve(entry))
    }

    @Test
    fun `only the start of the file is read`() {
        val ranges = mutableListOf<Pair<Long, Int>>()
        val recording = object : FileSystemRepository by files {
            override fun readRange(entry: FileHandle, offset: Long, length: Int): ByteArray {
                ranges += offset to length
                return files.readRange(entry, offset, length)
            }
        }

        resolve(add(UNNAMED), recording)

        assertEquals(listOf(0L to 65_536), ranges)
    }
}
