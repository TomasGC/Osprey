package app.osprey.desktop.media

import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.testing.TimedTest
import app.osprey.media.HeicSamples
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopRotationUnreadableTest : TimedTest() {

    private lateinit var folder: Path
    private val reader = DesktopMediaMetadataReader()

    @Before
    fun setUp() {
        folder = Files.createTempDirectory("osprey-rotation-test")
    }

    @After
    fun tearDown() {
        folder.toFile().deleteRecursively()
    }

    private fun photo(name: String, bytes: ByteArray) = PathHandle(Files.write(folder.resolve(name), bytes))

    @Test
    fun `a heic whose rotation is there, or that has none, is not unreadable`() {
        assertFalse(reader.rotationUnreadable(photo("rotated.heic", HeicSamples.rotated.bytes)))
        assertFalse(reader.rotationUnreadable(photo("plain.HEIF", HeicSamples.plain.bytes)))
    }

    @Test
    fun `a heic that cannot be read, or is gone, is unreadable`() {
        assertTrue(reader.rotationUnreadable(photo("broken.heic", ByteArray(40))))
        assertTrue(reader.rotationUnreadable(PathHandle(folder.resolve("missing.heic"))))
    }

    @Test
    fun `other formats never are`() {
        assertFalse(reader.rotationUnreadable(photo("broken.jpg", ByteArray(40))))
    }
}
