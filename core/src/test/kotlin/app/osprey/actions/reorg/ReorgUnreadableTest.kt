package app.osprey.actions.reorg

import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.media.CaptureRead
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.media.MediaDate
import app.osprey.media.MediaDateSource
import app.osprey.media.MediaMetadataReader
import app.osprey.settings.InputMode
import app.osprey.text.english
import java.io.IOException
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val LOCKED = "IMG_20180101_000000.jpg"
private const val GOOD = "IMG_20190101_000000.jpg"
private const val SAME = "same content"

/** Reorg and the files that cannot be read (#192): neither their bytes nor their hash can be had. */
class ReorgUnreadableTest {

    private val files = FakeFileSystemRepository()
    private val locked = mutableSetOf<FileHandle>()
    private val unhashable = mutableSetOf<FileHandle>() // opens, and fails further in (#195)
    private val fs = object : FileSystemRepository by files {
        override fun readRange(entry: FileHandle, offset: Long, length: Int): ByteArray {
            refuse(entry)
            return files.readRange(entry, offset, length)
        }

        override fun contentHash(entry: FileHandle): String {
            refuse(entry)
            if (entry in unhashable) throw IOException("bad sector")
            return files.contentHash(entry)
        }

        private fun refuse(entry: FileHandle) {
            if (entry in locked) throw IOException("gone")
        }
    }
    private val reader = FakeMediaMetadataReader()
    private val planner = ReorgPlanner(fs, reader)
    private val output = files.addFolder(files.root, "Library")
    private val camera = files.addFolder(files.root, "Camera")

    private fun file(parent: FileHandle, name: String, content: String = name): FileHandle =
        files.addFile(parent, name, content.toByteArray())

    private fun source(mode: InputMode) = listOf(ReorgSource(camera, "Camera", mode))

    private fun names(folder: FileHandle) = files.list(folder).map { it.name }

    @Test
    fun `an unreadable input file is listed and not planned, in either mode`() {
        locked += file(camera, LOCKED)
        file(camera, GOOD)

        InputMode.entries.forEach { mode ->
            val plan = planner.plan(output, source(mode))

            assertEquals(listOf("Camera/$LOCKED"), plan.unreadable)
            assertEquals(listOf("Camera/$GOOD"), plan.items.map { it.label })
            assertEquals(emptyList<String>(), plan.undated)
        }
    }

    @Test
    fun `apply leaves an unreadable input file where it is`() {
        locked += file(camera, LOCKED)
        file(camera, GOOD)

        planner.apply(planner.plan(output, source(InputMode.MOVE)), output)

        assertEquals(listOf(LOCKED), names(camera))
    }

    @Test
    fun `an unreadable misfiled library file is not refiled`() {
        val misfiled = files.addFolder(output, "2020")
        locked += file(misfiled, LOCKED)

        val plan = planner.plan(output, emptyList())
        planner.apply(plan, output)

        assertEquals(listOf("2020/$LOCKED"), plan.unreadable)
        assertEquals(emptyList<ReorgItem>(), plan.items)
        assertEquals(listOf(LOCKED), names(misfiled))
    }

    @Test
    fun `an input the size of an unreadable library file is still planned`() {
        val year = files.addFolder(output, "2018")
        locked += file(year, LOCKED, SAME)
        file(camera, LOCKED, SAME)

        val plan = planner.plan(output, source(InputMode.MOVE))

        assertEquals(listOf("2018/$LOCKED"), plan.unreadable)
        val item = plan.items.single()
        assertTrue("suffixed, not over the library file: ${item.destName}", item.destName != LOCKED)
    }

    @Test
    fun `an unreadable input the size of a library file is not compared`() {
        val year = files.addFolder(output, "2018")
        file(year, GOOD, SAME)
        locked += file(camera, LOCKED, SAME)

        val plan = planner.plan(output, source(InputMode.MOVE))

        assertEquals(listOf("Camera/$LOCKED"), plan.unreadable)
        assertEquals(emptyList<ReorgDuplicate>(), plan.duplicates)
    }

    @Test
    fun `an input whose date is inside is planned though its start cannot be read`() {
        val handle = file(camera, "a.jpg")
        reader.setCaptureDateTime(handle, MediaDate(LocalDateTime.of(2018, 6, 15, 12, 0), MediaDateSource.EXIF))
        locked += handle

        val plan = planner.plan(output, source(InputMode.COPY))

        assertEquals(listOf("Camera/a.jpg"), plan.items.map { it.label })
    }

    @Test
    fun `the date of an input already in the library is read once`() {
        file(files.addFolder(output, "2018"), GOOD, SAME)
        val input = file(camera, GOOD, SAME)
        var reads = 0
        val counting = object : MediaMetadataReader by reader {
            override fun readCaptureDate(entry: FileHandle): CaptureRead {
                if (entry == input) reads++
                return reader.readCaptureDate(entry)
            }
        }

        val plan = ReorgPlanner(fs, counting).plan(output, source(InputMode.MOVE))

        assertEquals(LocalDateTime.of(2019, 1, 1, 0, 0), plan.duplicates.single().input.date)
        assertEquals(1, reads)
    }

    @Test
    fun `an input that cannot be hashed is listed and the scan goes on`() {
        file(files.addFolder(output, "2019"), "other.jpg", SAME)
        unhashable += file(camera, GOOD, SAME)
        file(camera, "IMG_20190202_000000.jpg")

        InputMode.entries.forEach { mode ->
            val plan = planner.plan(output, source(mode))

            assertEquals(listOf("Camera/$GOOD"), plan.unreadable)
            assertEquals(listOf("Camera/IMG_20190202_000000.jpg"), plan.items.map { it.label })
            assertEquals(emptyList<ReorgDuplicate>(), plan.duplicates)
        }
    }

    @Test
    fun `a library file that cannot be hashed is listed once and no longer a match`() {
        val year = files.addFolder(output, "2018")
        unhashable += file(year, LOCKED, SAME)
        file(camera, LOCKED, SAME)
        file(camera, GOOD, SAME)

        val plan = planner.plan(output, source(InputMode.MOVE))

        assertEquals(listOf("2018/$LOCKED"), plan.unreadable)
        assertEquals(listOf("Camera/$LOCKED"), plan.items.map { it.label })
        assertEquals(listOf("Camera/$GOOD"), plan.alreadyInOutput)
        assertEquals(emptyList<ReorgDuplicate>(), plan.duplicates)
    }

    @Test
    fun `a misfiled library file that cannot be hashed is not refiled`() {
        val misfiled = files.addFolder(output, "2020")
        unhashable += file(misfiled, LOCKED, SAME)
        file(camera, GOOD, SAME)

        val plan = planner.plan(output, source(InputMode.COPY))
        planner.apply(plan, output)

        assertEquals(listOf("2020/$LOCKED"), plan.unreadable)
        assertEquals(listOf("Camera/$GOOD"), plan.items.map { it.label })
        assertEquals(listOf(LOCKED), names(misfiled))
    }

    @Test
    fun `a library file that cannot be hashed is not listed when no input has its size`() {
        val misfiled = files.addFolder(output, "2020")
        unhashable += file(misfiled, LOCKED, SAME)
        file(camera, GOOD, "a different, longer content")

        val plan = planner.plan(output, source(InputMode.COPY))

        assertEquals(emptyList<String>(), plan.unreadable)
        assertEquals(listOf("2020/$LOCKED", "Camera/$GOOD"), plan.items.map { it.label })
    }

    @Test
    fun `describe logs an UNREADABLE line and counts no item`() {
        locked += file(camera, LOCKED)
        val lines = mutableListOf<String>()

        val count = planner.describe(planner.plan(output, source(InputMode.COPY))) { lines.add(it.english()) }

        assertEquals(listOf("  UNREADABLE Camera/$LOCKED"), lines)
        assertEquals(0, count)
    }
}
