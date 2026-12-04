package app.osprey.android.filesystem

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.database.Cursor
import android.database.CursorWrapper
import android.net.Uri
import android.provider.DocumentsContract.Document
import android.test.mock.MockPackageManager
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.filesystem.DirectoryNotEmptyException
import app.osprey.filesystem.FileEntry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

private const val SMALL_FOLDER = 10
private const val LARGE_FOLDER = 60
private const val CHILDREN_SEGMENT = "children"

/**
 * Listing through the real Storage Access Framework (#166): the number of provider calls must not grow with the number
 * of files, and what a listed entry says and can do stays what it was when each file was asked on its own.
 */
@RunWith(AndroidJUnit4::class)
class SafListInstrumentedTest {

    private val base = InstrumentationRegistry.getInstrumentation().targetContext
    private val counting = QueryCountingContext(base)
    private val fs = AndroidFileSystemRepository(counting)
    private var testRoot: DocumentFile? = null

    @Before
    fun setUp() {
        testRoot = SafGrant.workFolder(base, "osprey_list_test")
        assumeTrue(SafGrant.SKIP_REASON, testRoot != null)
    }

    @After
    fun tearDown() {
        testRoot?.delete()
    }

    private fun root() = DocumentFile.fromTreeUri(counting, testRoot!!.uri)!!

    private fun folder(name: String) = root().createDirectory(name)!!

    private fun DocumentFile.file(name: String, content: String = name): DocumentFile {
        val file = createFile("image/jpeg", name)!!
        write(file.uri, content)
        return file
    }

    private fun write(uri: Uri, content: String) {
        counting.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(content.toByteArray()) }
    }

    private fun list(folder: DocumentFile): List<FileEntry> = fs.list(AndroidFileHandle(folder))

    private fun List<FileEntry>.named(name: String) = single { it.name == name }

    private fun filled(name: String, files: Int): DocumentFile {
        val folder = folder(name)
        repeat(files) { folder.file("f_$it.jpg") }
        folder.createDirectory("sub")!!
        return folder
    }

    @Test
    fun theProviderCallsOfAListDoNotGrowWithTheFolder() {
        fun queriesOf(folder: DocumentFile, entries: Int): Int {
            counting.resetQueries()
            assertEquals(entries, list(folder).size)
            return counting.queries
        }

        val small = queriesOf(filled("small", SMALL_FOLDER), SMALL_FOLDER + 1)
        val large = queriesOf(filled("large", LARGE_FOLDER), LARGE_FOLDER + 1)

        assertEquals("with $LARGE_FOLDER files it must cost what it costs with $SMALL_FOLDER", small, large)
    }

    // Building a document from an id asks the package manager, which is no provider query but costs as much (#166).
    @Test
    fun aListDoesNotAskTheSystemAboutEachFile() {
        fun lookupsOf(folder: DocumentFile): Int {
            counting.resetQueries()
            list(folder)
            return counting.packageLookups
        }

        assertEquals(lookupsOf(filled("small", SMALL_FOLDER)), lookupsOf(filled("large", LARGE_FOLDER)))
    }

    @Test
    fun aListGivesNamesKindsAndSizes() {
        val folder = folder("kinds")
        folder.file("a.jpg", "12345")
        folder.createDirectory("sub")!!

        val entries = list(folder).map { Triple(it.name, it.isDirectory, it.sizeBytes) }.toSet()

        assertEquals(setOf(Triple("a.jpg", false, 5L), Triple("sub", true, 0L)), entries)
    }

    @Test
    fun aListedEntryKeepsWhatWasReadWhileItsHandleStaysLive() {
        val folder = folder("stale")
        val file = folder.file("a.jpg", "12345")

        val entry = list(folder).named("a.jpg")
        write(file.uri, "1234567890")

        assertEquals(5L, entry.sizeBytes)
        assertEquals(10L, fs.size(entry.handle))
        assertEquals("a.jpg", fs.name(entry.handle))
    }

    @Test
    fun aListedFileCanBeRenamedAndRenamedAgain() {
        val folder = folder("rename")
        folder.file("a.jpg", "one")
        val entry = list(folder).named("a.jpg")

        val renamed = fs.rename(entry.handle, "b.jpg")
        fs.rename(renamed, "B.jpg")

        assertEquals(listOf("B.jpg"), list(folder).map { it.name })
        assertEquals("one", String(fs.readBytes(renamed)))
    }

    // The check needs the folder the file was listed in: without it only the provider's own refusal is left.
    @Test
    fun aListedFileCannotTakeTheNameOfAnotherInAnyCase() {
        val folder = folder("taken")
        folder.file("a.jpg")
        folder.file("b.jpg")
        val entry = list(folder).named("a.jpg")

        val refusal = runCatching { fs.rename(entry.handle, "B.JPG") }.exceptionOrNull()

        assertEquals("B.JPG already exists", refusal?.message)
        assertEquals(setOf("a.jpg", "b.jpg"), list(folder).map { it.name }.toSet())
    }

    @Test
    fun aRenamedFileStillKnowsItsFolder() {
        val source = folder("renamed_source")
        val destination = folder("renamed_destination")
        source.file("a.jpg")
        source.file("b.jpg")
        val renamed = fs.rename(list(source).named("a.jpg").handle, "c.jpg")

        val refusal = runCatching { fs.rename(renamed, "B.JPG") }.exceptionOrNull()
        fs.move(renamed, AndroidFileHandle(destination))

        assertEquals("B.JPG already exists", refusal?.message)
        assertEquals(listOf("b.jpg"), list(source).map { it.name })
        assertEquals(listOf("c.jpg"), list(destination).map { it.name })
    }

    // Another app removes the file during a scan: the entry keeps what was read, and only acting on it fails.
    @Test
    fun aFileRemovedAfterTheListFailsOnlyWhenActedOn() {
        val folder = folder("removed")
        val destination = folder("removed_destination")
        val file = folder.file("a.jpg", "12345")
        folder.file("b.jpg")
        val entries = list(folder)
        file.delete()

        val move = runCatching { fs.move(entries.named("a.jpg").handle, AndroidFileHandle(destination)) }
        fs.move(entries.named("b.jpg").handle, AndroidFileHandle(destination))

        assertEquals(5L, entries.named("a.jpg").sizeBytes)
        assertEquals(0L, fs.size(entries.named("a.jpg").handle))
        assertEquals(true, move.isFailure)
        assertEquals(listOf("b.jpg"), list(destination).map { it.name })
    }

    @Test
    fun aListedFileCanBeMoved() {
        val source = folder("source")
        val destination = folder("destination")
        source.file("a.jpg", "one")

        val moved = fs.move(list(source).named("a.jpg").handle, AndroidFileHandle(destination), "c.jpg")

        assertEquals(emptyList<String>(), list(source).map { it.name })
        assertEquals(listOf("c.jpg"), list(destination).map { it.name })
        assertEquals("one", String(fs.readBytes(moved)))
    }

    @Test
    fun theContentOfAListedFileCanBeReplaced() {
        val folder = folder("replace")
        folder.file("a.jpg", "one")
        val entry = list(folder).named("a.jpg")

        fs.replaceContent(entry.handle, "three".toByteArray())

        assertEquals(listOf("a.jpg"), list(folder).map { it.name })
        assertEquals("three", String(fs.readBytes(entry.handle)))
    }

    @Test
    fun aListedFolderCanBeListedAndTakeAFile() {
        val parent = folder("parent")
        parent.createDirectory("sub")!!.file("inside.jpg")
        parent.file("a.jpg")
        val entries = list(parent)

        fs.move(entries.named("a.jpg").handle, entries.named("sub").handle)

        assertEquals(setOf("inside.jpg", "a.jpg"), fs.list(entries.named("sub").handle).map { it.name }.toSet())
    }

    // A provider may leave a column empty: the entry says no name, no size, and is not a folder.
    @Test
    fun anEmptyColumnReadsAsNoNameNoSizeAndAFile() {
        val folder = folder("empty_columns")
        folder.file("a.jpg", "12345")
        val blank = setOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE, Document.COLUMN_MIME_TYPE)
        // Every answer about the files; the folder itself must still say it is one.
        counting.answer = { uri, cursor -> if (uri == folder.uri) cursor else cursor?.let { Blanked(it, blank) } }

        val entry = list(folder).single()

        assertEquals(Triple("", false, 0L), Triple(entry.name, entry.isDirectory, entry.sizeBytes))
    }

    @Test
    fun aListTheProviderRefusesIsEmpty() {
        val folder = folder("refused")
        folder.file("a.jpg")
        counting.answer = { uri, cursor ->
            if (uri.lastPathSegment == CHILDREN_SEGMENT) throw SecurityException("refused") else cursor
        }

        assertEquals(emptyList<FileEntry>(), list(folder))
    }

    // The storage deletes a folder with its contents: not knowing what is in it must never read as nothing in it.
    @Test
    fun aFolderWhoseChildrenCannotBeReadIsNotDeleted() {
        val folder = folder("unreadable")
        folder.file("a.jpg")
        counting.answer = { uri, cursor ->
            if (uri.lastPathSegment == CHILDREN_SEGMENT) throw SecurityException("refused") else cursor
        }

        assertThrows(DirectoryNotEmptyException::class.java) { fs.deleteEmptyFolder(AndroidFileHandle(folder)) }

        counting.answer = { _, cursor -> cursor }
        assertEquals(listOf("a.jpg"), list(folder).map { it.name })
    }

    @Test
    fun onlyAnEmptyFolderIsDeleted() {
        val parent = folder("deletion")
        parent.createDirectory("empty")!!
        parent.createDirectory("full")!!.file("a.jpg")
        val entries = list(parent)

        assertThrows(DirectoryNotEmptyException::class.java) { fs.deleteEmptyFolder(entries.named("full").handle) }
        fs.deleteEmptyFolder(entries.named("empty").handle)

        assertEquals(listOf("full"), list(parent).map { it.name })
    }

    // The library takes a URI for the tree's root when it does not see a documents provider behind it (#166): a listed
    // file must then be refused, never answered or acted on as the folder the user granted.
    @Test
    fun aListedFileTheLibraryWouldTakeForTheRootIsRefused() {
        val folder = folder("hidden")
        folder.file("a.jpg")
        val blind = AndroidFileSystemRepository(WithoutDocumentStorage(base))
        val entry = blind.list(AndroidFileHandle(folder)).single()

        val refusal = assertThrows(IllegalStateException::class.java) { blind.name(entry.handle) }

        assertEquals(true, refusal.message!!.startsWith("cannot open "))
    }

    // Plain file: documents have no provider to query, and no tree id to query it with.
    @Test
    fun aPlainFolderIsListed() {
        val plain = File(base.cacheDir, "plain_list_${System.nanoTime()}").also { it.mkdirs() }
        try {
            File(plain, "a.jpg").writeText("12345")
            File(plain, "sub").mkdirs()

            val entries = list(DocumentFile.fromFile(plain)).map { Triple(it.name, it.isDirectory, it.sizeBytes) }

            assertEquals(setOf(Triple("a.jpg", false, 5L), Triple("sub", true, 0L)), entries.toSet())
        } finally {
            plain.deleteRecursively()
        }
    }
}

/** A context whose package manager knows no documents provider. */
private class WithoutDocumentStorage(base: Context) : ContextWrapper(base) {
    // MockPackageManager is deprecated, and still the platform's only package manager a test can extend.
    @Suppress("DEPRECATION")
    override fun getPackageManager(): PackageManager = object : MockPackageManager() {
        override fun queryIntentContentProviders(intent: Intent, flags: Int): MutableList<ResolveInfo> =
            mutableListOf()
    }
}

/** [cursor] as a provider would give it with nothing in the [blank] columns. */
private class Blanked(cursor: Cursor, private val blank: Set<String>) : CursorWrapper(cursor) {
    private fun isBlank(column: Int) = getColumnName(column) in blank

    override fun isNull(columnIndex: Int) = isBlank(columnIndex) || super.isNull(columnIndex)

    override fun getString(columnIndex: Int): String? =
        if (isBlank(columnIndex)) null else super.getString(columnIndex)

    override fun getLong(columnIndex: Int): Long = if (isBlank(columnIndex)) 0 else super.getLong(columnIndex)

    override fun getInt(columnIndex: Int): Int = if (isBlank(columnIndex)) 0 else super.getInt(columnIndex)
}
