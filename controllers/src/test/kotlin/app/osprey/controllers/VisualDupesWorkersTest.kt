package app.osprey.controllers

import app.osprey.actions.trash.TrashLocation
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.media.MediaMetadataReader
import app.osprey.media.PixelBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Test

private const val WORKERS = 3
private const val SIDE = 8
private const val WAIT_SECONDS = 3L

/** The number of photos a Visual Dupes scan decodes at once is the controller's own setting. */
class VisualDupesWorkersTest {

    private val fs = FakeFileSystemRepository()
    private val reader = FakeMediaMetadataReader()
    private val year = fs.addFolder(fs.root, "2019")

    private fun picture(name: String) {
        reader.setFrame(fs.addFile(year, name), PixelBuffer(SIDE, SIDE, IntArray(SIDE * SIDE) { it }))
    }

    @Test
    fun `a scan decodes as many photos at once as the controller has scan workers`() {
        listOf("a.jpg", "b.jpg", "c.jpg").forEach(::picture)
        val together = CountDownLatch(WORKERS)
        val alone = AtomicInteger()
        // Every decode waits for the others. A scan that runs fewer than WORKERS at once leaves some of them waiting
        // in vain until the limit.
        val gated = object : MediaMetadataReader by reader {
            override fun decodeFrame(entry: FileHandle, maxSide: Int?): PixelBuffer? {
                together.countDown()
                if (!together.await(WAIT_SECONDS, TimeUnit.SECONDS)) alone.incrementAndGet()
                return reader.decodeFrame(entry, maxSide)
            }
        }
        val controller = VisualDupesController(
            fs, gated, immediateJobQueue(), scanWorkers = WORKERS,
        ) { TrashLocation(fs.root, "2019") }

        controller.onScan(year)

        assertEquals(WORKERS, controller.scanWorkers)
        assertEquals("decodes that waited for the others in vain", 0, alone.get())
    }

    @Test
    fun `a controller decodes one photo at a time unless it is given more workers`() {
        val controller = VisualDupesController(fs, reader, immediateJobQueue()) { TrashLocation(fs.root, "2019") }

        assertEquals(1, controller.scanWorkers)
    }
}
