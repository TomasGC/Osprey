package app.osprey.actions.dedupe

import app.osprey.actions.trash.TrashLocation
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.text.english
import java.io.IOException
import java.nio.file.NoSuchFileException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

private const val SAME = "same content"

/** Dedupe and the files that cannot be read to be compared (#195). */
class DedupeUnreadableTest {

    private val files = FakeFileSystemRepository()
    private val refused = mutableMapOf<FileHandle, Throwable>()
    private val fs = object : FileSystemRepository by files {
        override fun contentHash(entry: FileHandle): String {
            refused[entry]?.let { throw it }
            return files.contentHash(entry)
        }
    }
    private val year: FileHandle = files.addFolder(files.root, "2019")
    private val trash = TrashLocation(files.root, "2019")
    private val planner = DedupePlanner(fs)

    private fun file(name: String, content: String = SAME): FileHandle =
        files.addFile(year, name, content.toByteArray())

    private fun unreadable(name: String, cause: Throwable = IOException("bad sector")) {
        refused[file(name)] = cause
    }

    @Test
    fun `an unreadable file is listed and the scan goes on`() {
        file("b.jpg")
        file("cc.jpg")
        unreadable("zzz.jpg")

        val plan = planner.plan(year, trash)

        assertEquals(listOf("zzz.jpg"), plan.unreadable)
        assertEquals(listOf("cc.jpg"), plan.moves.map { it.sourceName })
        assertEquals(listOf("b.jpg"), plan.moves.map { it.keepName })
    }

    @Test
    fun `an unreadable file is never the one that wins`() {
        unreadable("a.jpg")
        file("bb.jpg")
        file("ccc.jpg")

        val plan = planner.plan(year, trash)

        assertEquals(listOf("ccc.jpg"), plan.moves.map { it.sourceName })
        assertEquals(listOf("bb.jpg"), plan.moves.map { it.keepName })
    }

    @Test
    fun `an unreadable file is never moved, even when it is the longest name`() {
        file("a.jpg")
        unreadable("a-longer-name.jpg")

        val plan = planner.plan(year, trash)

        assertEquals(emptyList<DedupeMove>(), plan.moves)
        assertEquals(listOf("a-longer-name.jpg"), plan.unreadable)
    }

    @Test
    fun `a file removed in the meantime is unreadable too`() {
        file("a.jpg")
        unreadable("b.jpg", NoSuchFileException("b.jpg"))

        val plan = planner.plan(year, trash)

        assertEquals(listOf("b.jpg"), plan.unreadable)
        assertEquals(emptyList<DedupeMove>(), plan.moves)
    }

    @Test
    fun `unreadable files are listed in name order`() {
        unreadable("b.jpg")
        unreadable("a.jpg")

        assertEquals(listOf("a.jpg", "b.jpg"), planner.plan(year, trash).unreadable)
    }

    @Test
    fun `a file with no same-size neighbour is not read, so is never listed`() {
        refused[file("alone.jpg", "unique size!")] = IOException("never read")

        val plan = planner.plan(year, trash)

        assertEquals(emptyList<String>(), plan.unreadable)
    }

    @Test
    fun `an error that is not a file failure still stops the scan`() {
        file("a.jpg")
        unreadable("b.jpg", IllegalArgumentException("a bug"))

        assertThrows(IllegalArgumentException::class.java) { planner.plan(year, trash) }
    }

    @Test
    fun `describe logs an UNREADABLE line and counts no move`() {
        file("a.jpg")
        unreadable("b.jpg")
        val lines = mutableListOf<String>()

        val count = planner.describe(planner.plan(year, trash)) { lines.add(it.english()) }

        assertEquals(listOf("  UNREADABLE b.jpg"), lines)
        assertEquals(0, count)
    }

    @Test
    fun `the summary counts the moves and the unreadable files`() {
        file("a.jpg")
        file("bb.jpg")
        unreadable("c.jpg")

        assertEquals("count=1  unreadable=1", dedupeSummary(planner.plan(year, trash)).english())
    }

    @Test
    fun `apply trashes the readable duplicate and leaves the unreadable file where it is`() {
        file("a.jpg")
        file("bb.jpg")
        unreadable("c.jpg")

        planner.apply(planner.plan(year, trash), trash)

        assertEquals(listOf("a.jpg", "c.jpg"), files.list(year).map { it.name }.sorted())
    }
}
