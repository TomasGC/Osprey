package app.osprey.desktop

import app.osprey.actions.visual.VisualDupePlanner
import app.osprey.desktop.filesystem.DesktopFileSystemRepository
import app.osprey.desktop.filesystem.PathHandle
import app.osprey.desktop.media.uprightDesktopMediaMetadataReader
import app.osprey.desktop.testing.TimedTest
import java.awt.image.BufferedImage
import java.nio.file.Files
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Damaged files of each kind through the real reader and the real `ffmpeg` (#87). */
class UnreadableFilesRealTest : TimedTest() {

    @Test
    fun `damaged photos and videos are named, a good photo is not, and no tool is missing`() {
        val folder = Files.createTempDirectory("osprey-unreadable")
        try {
            listOf("a.jpg", "b.png", "c.heic", "d.mp4").forEach { Files.writeString(folder.resolve(it), "not media") }
            ImageIO.write(BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB), "jpg", folder.resolve("good.jpg").toFile())
            val reader = uprightDesktopMediaMetadataReader()

            val plan = VisualDupePlanner(DesktopFileSystemRepository(), reader, 4).plan(PathHandle(folder))

            assertEquals(listOf("a.jpg", "b.png", "c.heic", "d.mp4"), plan.unreadable)
            assertNull(reader.missingTool())
        } finally {
            folder.toFile().deleteRecursively()
        }
    }
}
