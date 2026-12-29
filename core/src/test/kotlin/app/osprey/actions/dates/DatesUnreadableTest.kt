package app.osprey.actions.dates

import app.osprey.filesystem.FakeFileSystemRepository
import app.osprey.filesystem.FaultyFileSystemRepository
import app.osprey.media.FakeMediaMetadataReader
import app.osprey.text.english
import java.io.IOException
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

private const val LOCKED_NAMED = "IMG_20210503_100000.jpg"
private const val LOCKED_UNNAMED = "scan.jpg"
private const val READABLE = "IMG_20210504_100000.jpg"

/** Dates and the files that cannot be read (#192). */
class DatesUnreadableTest {

    private val files = FakeFileSystemRepository()
    private val fs = FaultyFileSystemRepository(files).apply {
        failRead = { if (files.name(it) == READABLE) null else IOException("gone") }
    }
    private val planner = DatesPlanner(fs, FakeMediaMetadataReader())

    private fun addAll() {
        listOf(LOCKED_NAMED, LOCKED_UNNAMED, READABLE).forEach { files.addFile(files.root, it) }
    }

    @Test
    fun `plan lists an unreadable file and plans nothing for it`() {
        addAll()

        val plan = planner.plan(files.root)

        assertEquals(setOf(LOCKED_NAMED, LOCKED_UNNAMED), plan.unreadable.map { it.name }.toSet())
        assertEquals(listOf(READABLE), plan.fixes.map { it.name })
        assertEquals(emptyList<String>(), plan.unfixable.map { it.name })
    }

    @Test
    fun `apply leaves the dates of an unreadable file as they were`() {
        addAll()
        val locked = files.list(files.root).single { it.name == LOCKED_NAMED }.handle
        val before = files.readTimestamps(locked)

        planner.apply(planner.plan(files.root), ZoneOffset.UTC)

        assertEquals(before, files.readTimestamps(locked))
    }

    @Test
    fun `describe logs an UNREADABLE line and counts it as no fix`() {
        files.addFile(files.root, LOCKED_UNNAMED)
        val lines = mutableListOf<String>()

        val counts = planner.describe(planner.plan(files.root)) { lines.add(it.english()) }

        assertEquals(listOf("  UNREADABLE $LOCKED_UNNAMED"), lines)
        assertEquals(0 to 0, counts)
    }
}
