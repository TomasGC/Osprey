package app.osprey.actions.dedupe

import app.osprey.actions.trash.TrashLocation
import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import org.junit.Assert.assertEquals
import org.junit.Test

private const val SAME = "same content"

/** Dedupe compares content through the file system's chunked hash, never by loading a whole file (#202). */
class DedupeStreamingTest {

    private val files = FakeFileSystemRepository()
    private val hashed = mutableListOf<FileHandle>()
    private val fs = object : FileSystemRepository by files {
        override fun readBytes(entry: FileHandle): ByteArray =
            throw UnsupportedOperationException("a whole file was loaded into memory")

        override fun contentHash(entry: FileHandle): String {
            hashed += entry
            return files.contentHash(entry)
        }
    }
    private val year: FileHandle = files.addFolder(files.root, "2019")
    private val trash = TrashLocation(files.root, "2019")
    private val planner = DedupePlanner(fs)

    @Test
    fun `duplicates are found without loading a whole file`() {
        files.addFile(year, "a.jpg", SAME.toByteArray())
        files.addFile(year, "bb.jpg", SAME.toByteArray())

        val plan = planner.plan(year, trash)

        assertEquals(listOf("bb.jpg"), plan.moves.map { it.sourceName })
        assertEquals(listOf("a.jpg"), plan.moves.map { it.keepName })
    }

    @Test
    fun `same-size files with different content are told apart`() {
        files.addFile(year, "a.jpg", "aaaaa".toByteArray())
        files.addFile(year, "b.jpg", "bbbbb".toByteArray())

        assertEquals(emptyList<DedupeMove>(), planner.plan(year, trash).moves)
    }

    @Test
    fun `only files that share a size are hashed`() {
        files.addFile(year, "a.jpg", SAME.toByteArray())
        files.addFile(year, "bb.jpg", SAME.toByteArray())
        files.addFile(year, "alone.jpg", "a different length".toByteArray())

        planner.plan(year, trash)

        assertEquals(setOf("a.jpg", "bb.jpg"), hashed.map { files.name(it) }.toSet())
        assertEquals(2, hashed.size)
    }
}
