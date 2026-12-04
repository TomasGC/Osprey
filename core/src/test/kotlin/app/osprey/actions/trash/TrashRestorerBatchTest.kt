package app.osprey.actions.trash

import app.osprey.filesystem.CountingFileSystemRepository
import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.filesystem.FileHandle
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

private const val YEAR = "2019"
private const val ANOTHER_APP = "another app"

/** Settling many conflicts reads each folder once (#163), and still never overwrites. */
class TrashRestorerBatchTest {

    private val lib = TrashTestLibrary()

    /** [count] Trash files whose names the library holds. */
    private fun conflicts(count: Int, library: TrashTestLibrary = lib): List<RestoreConflict> {
        val entries = (0 until count).map {
            library.library(YEAR, "c$it.jpg", "library $it".toByteArray())
            library.trash(YEAR, TrashAction.DEDUPE, "c$it.jpg", "trash $it".toByteArray())
        }
        return TrashRestorer(library.fs).plan(library.root, entries).conflicts
    }

    /** Two Trash files of one name, which the library holds too. */
    private fun twinConflicts(): List<RestoreConflict> {
        lib.library(YEAR, "c.jpg", "library".toByteArray())
        val entries = listOf(
            lib.trash(YEAR, TrashAction.DEDUPE, "c.jpg", "dedupe".toByteArray()),
            lib.trash(YEAR, TrashAction.VISUAL_DUPES, "c.jpg", "visual".toByteArray()),
        )
        return TrashRestorer(lib.fs).plan(lib.root, entries).conflicts
    }

    private fun listsToSettle(count: Int, choice: ConflictChoice): Int {
        val library = TrashTestLibrary()
        val conflicts = conflicts(count, library)
        val counting = CountingFileSystemRepository(library.fs)

        val settled = TrashRestorer(counting).resolveAll(library.root, conflicts, choice)
        assertEquals(emptyList<TrashFailure>(), settled.failures)

        return counting.lists
    }

    private fun folder(vararg path: String): FileHandle {
        var current = lib.root
        for (segment in path) current = lib.fs.list(current).single { it.name == segment }.handle
        return current
    }

    private fun textOf(vararg path: String): String = String(lib.fs.readBytes(folder(*path)))

    private fun allTexts(from: FileHandle = lib.root): List<String> = lib.fs.list(from).flatMap {
        if (it.isDirectory) allTexts(it.handle) else listOf(String(lib.fs.readBytes(it.handle)))
    }.sorted()

    private fun nameOf(file: FileHandle, vararg parent: String): String =
        lib.fs.list(folder(*parent)).single { it.handle == file }.name

    /** Another app empties the folder called [name] and removes it. */
    private fun deleteFolder(name: String) {
        val doomed = folder(name)
        lib.fs.list(doomed).forEach { lib.fs.delete(it.handle) }
        lib.fs.deleteEmptyFolder(doomed)
    }

    @Test
    fun `keeping every Trash copy reads each folder once`() {
        assertEquals(listsToSettle(1, ConflictChoice.TRASH_COPY), listsToSettle(3, ConflictChoice.TRASH_COPY))
    }

    @Test
    fun `keeping every pair of copies reads each folder once`() {
        assertEquals(listsToSettle(1, ConflictChoice.BOTH), listsToSettle(3, ConflictChoice.BOTH))
    }

    @Test
    fun `restoring several files of one year looks up its folder once`() {
        val entries = (0 until 3).map { lib.trash(YEAR, TrashAction.DEDUPE, "a$it.jpg") }
        val counting = CountingFileSystemRepository(lib.fs)
        val restorer = TrashRestorer(counting)

        val result = restorer.restore(lib.root, restorer.plan(lib.root, entries))

        assertEquals(3, result.restored)
        assertEquals(1, counting.folderCreations)
    }

    @Test
    fun `keeping two Trash copies of one name loses none of the three files`() {
        TrashRestorer(lib.fs).resolveAll(lib.root, twinConflicts(), ConflictChoice.TRASH_COPY)

        assertEquals(listOf("dedupe", "library", "visual"), allTexts())
    }

    @Test
    fun `keeping both for two files of one name gives each its own name`() {
        val failures = TrashRestorer(lib.fs).resolveAll(lib.root, twinConflicts(), ConflictChoice.BOTH).failures

        assertEquals(emptyList<TrashFailure>(), failures)
        assertEquals(setOf("c.jpg", "c__dup1.jpg", "c__dup2.jpg"), lib.namesIn(YEAR))
    }

    @Test
    fun `a conflict whose Trash file vanished is reported and the others are settled`() {
        val conflicts = conflicts(3)
        lib.fs.delete(conflicts[1].entry.handle)

        val failures = TrashRestorer(lib.fs).resolveAll(lib.root, conflicts, ConflictChoice.BOTH).failures

        assertEquals(listOf(conflicts[1].entry.label), failures.map { it.label })
        assertEquals(5, lib.namesIn(YEAR).size)
    }

    @Test
    fun `a name another app takes in Replaced during the batch is not overwritten`() {
        val conflicts = conflicts(2)
        val faulty = FaultyFileSystemRepository(lib.fs)
        var moves = 0
        var taken = ""
        faulty.failMove = { entry ->
            // The third move parks the second library file.
            if (++moves == 3) {
                taken = nameOf(entry, YEAR)
                lib.fs.addFile(folder("Trash", YEAR, "Replaced"), taken, ANOTHER_APP.toByteArray())
            }
            null
        }

        val failures = TrashRestorer(faulty).resolveAll(lib.root, conflicts, ConflictChoice.TRASH_COPY).failures

        assertEquals(emptyList<TrashFailure>(), failures)
        assertEquals(ANOTHER_APP, textOf("Trash", YEAR, "Replaced", taken))
        assertEquals(
            setOf("c0.jpg", "c1.jpg", taken.removeSuffix(".jpg") + "__dup1.jpg"),
            lib.namesIn("Trash", YEAR, "Replaced"),
        )
    }

    @Test
    fun `a name another app takes in the library during the batch is not overwritten`() {
        val conflicts = conflicts(2)
        val faulty = FaultyFileSystemRepository(lib.fs)
        var moves = 0
        var intruder = ""
        faulty.failMove = { entry ->
            if (++moves == 2) {
                intruder = nameOf(entry, "Trash", YEAR, "Dedupe").removeSuffix(".jpg") + "__dup1.jpg"
                lib.fs.addFile(folder(YEAR), intruder, ANOTHER_APP.toByteArray())
            }
            null
        }

        val failures = TrashRestorer(faulty).resolveAll(lib.root, conflicts, ConflictChoice.BOTH).failures

        assertEquals(emptyList<TrashFailure>(), failures)
        assertEquals(ANOTHER_APP, textOf(YEAR, intruder))
        assertEquals(true, intruder.replace("__dup1", "__dup2") in lib.namesIn(YEAR))
    }

    @Test
    fun `after another app deletes the year folder one file fails and the next gets a new one`() {
        val entries = (0 until 3).map { lib.trash(YEAR, TrashAction.DEDUPE, "a$it.jpg") }
        val faulty = FaultyFileSystemRepository(lib.fs)
        var moves = 0
        faulty.failMove = {
            if (++moves == 2) {
                deleteFolder(YEAR)
                IOException("folder is gone")
            } else {
                null
            }
        }
        val restorer = TrashRestorer(faulty)

        val result = restorer.restore(lib.root, restorer.plan(lib.root, entries))

        assertEquals(2, result.restored)
        assertEquals(listOf("folder is gone"), result.failures.map { it.reason })
        assertEquals(1, lib.namesIn(YEAR).size)
    }

    @Test
    fun `after another app deletes the year folder during keep-both one file fails and the next gets a new one`() {
        val conflicts = conflicts(3)
        val faulty = FaultyFileSystemRepository(lib.fs)
        var moves = 0
        faulty.failMove = {
            if (++moves == 2) {
                deleteFolder(YEAR)
                IOException("folder is gone")
            } else {
                null
            }
        }

        val failures = TrashRestorer(faulty).resolveAll(lib.root, conflicts, ConflictChoice.BOTH).failures

        assertEquals(listOf("folder is gone"), failures.map { it.reason })
        assertEquals(1, lib.namesIn(YEAR).size)
    }

    @Test
    fun `a swap that fails for any reason puts the library file back and the others are settled`() {
        val conflicts = conflicts(3)
        val faulty = FaultyFileSystemRepository(lib.fs)
        var moves = 0
        // Moves 3 and 4 are the second conflict: its library file is parked, then its Trash file brought in.
        faulty.failMove = { if (++moves == 4) IOException("locked") else null }

        val failures = TrashRestorer(faulty).resolveAll(lib.root, conflicts, ConflictChoice.TRASH_COPY).failures

        assertEquals(listOf("locked"), failures.map { it.reason })
        assertEquals("trash 0", textOf(YEAR, "c0.jpg"))
        assertEquals("library 1", textOf(YEAR, "c1.jpg"))
        assertEquals("trash 2", textOf(YEAR, "c2.jpg"))
    }
}
