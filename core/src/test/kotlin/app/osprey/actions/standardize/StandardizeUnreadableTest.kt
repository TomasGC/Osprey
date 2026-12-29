package app.osprey.actions.standardize

import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.text.english
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

private const val LOCKED_NAMED = "download_20210503_100000.jpg"
private const val LOCKED_UNNAMED = "scan.jpg"
private const val LOCKED_STANDARD = "IMG_2021-05-03_10-00-00.jpg"
private const val READABLE = "download_20210504_100000.jpg"
private const val TWIN = "download_20210503_100000.jpg"
private const val DOCUMENT = "notes.txt"

/** Standardize and the files that cannot be read (#192). */
class StandardizeUnreadableTest {

    private val files = FakeFileSystemRepository()
    private var locked = setOf(LOCKED_NAMED, LOCKED_UNNAMED, LOCKED_STANDARD, DOCUMENT)
    private val fs = FaultyFileSystemRepository(files).apply {
        failRead = { if (files.name(it) in locked) IOException("gone") else null }
    }
    private val planner = StandardizePlanner(fs, FakeMediaMetadataReader())

    private fun add(vararg names: String) = names.forEach { files.addFile(files.root, it) }

    private fun names() = files.list(files.root).map { it.name }.toSet()

    @Test
    fun `plan lists an unreadable file and plans nothing for it`() {
        add(LOCKED_NAMED, LOCKED_UNNAMED, READABLE)

        val plan = planner.plan(files.root)

        assertEquals(setOf(LOCKED_NAMED, LOCKED_UNNAMED), plan.unreadable.map { it.name }.toSet())
        assertEquals(listOf(READABLE), plan.renames.map { it.sourceName })
        assertEquals(emptyList<String>(), plan.unfixable.map { it.name })
    }

    @Test
    fun `apply leaves the name of an unreadable file as it was`() {
        add(LOCKED_NAMED, READABLE)

        planner.apply(planner.plan(files.root))

        assertEquals(setOf(LOCKED_NAMED, "IMG_2021-05-04_10-00-00.jpg"), names())
    }

    @Test
    fun `an unreadable file with a standard name is listed`() {
        add(LOCKED_STANDARD)

        assertEquals(listOf(LOCKED_STANDARD), planner.plan(files.root).unreadable.map { it.name })
    }

    @Test
    fun `the name of an unreadable file stays taken`() {
        locked = setOf(LOCKED_STANDARD)
        add(LOCKED_STANDARD, TWIN)

        val rename = planner.plan(files.root).renames.single()

        assertEquals("IMG_2021-05-03_10-00-00__dup2.jpg", rename.targetName)
    }

    @Test
    fun `a file that is no photo or video is not read`() {
        add(DOCUMENT)

        assertEquals(emptyList<String>(), planner.plan(files.root).unreadable.map { it.name })
    }

    @Test
    fun `describe logs an UNREADABLE line and counts no rename`() {
        add(LOCKED_UNNAMED)
        val lines = mutableListOf<String>()

        val count = planner.describe(planner.plan(files.root)) { lines.add(it.english()) }

        assertEquals(listOf("  UNREADABLE $LOCKED_UNNAMED"), lines)
        assertEquals(0, count)
    }
}
