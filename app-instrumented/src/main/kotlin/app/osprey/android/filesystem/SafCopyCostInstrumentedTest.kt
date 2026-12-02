package app.osprey.android.filesystem

import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.filesystem.FileAlreadyExistsException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

private const val SMALL_FOLDER = 10
private const val LARGE_FOLDER = 60
private const val PARTIAL_SUFFIX = ".osprey-part"

/**
 * What a copy through the real Storage Access Framework costs (#86). Time per file grew with the destination folder
 * because looking a name up read the name of every file in it, one provider call each. The cost is counted in provider
 * calls, not in milliseconds, so the answer is the same on a fast emulator and a slow phone.
 */
@RunWith(AndroidJUnit4::class)
class SafCopyCostInstrumentedTest {

    private val base = InstrumentationRegistry.getInstrumentation().targetContext
    private val counting = QueryCountingContext(base)
    private val transfer = AndroidFileTransfer(counting)
    private val fs = AndroidFileSystemRepository(base)
    private var testRoot: DocumentFile? = null

    @Before
    fun setUp() {
        val granted = SafGrant.workFolder(base, "osprey_copy_cost_test")
        assumeTrue(SafGrant.SKIP_REASON, granted != null)
        testRoot = granted
    }

    @After
    fun tearDown() {
        testRoot?.delete()
    }

    private fun root() = DocumentFile.fromTreeUri(counting, testRoot!!.uri)!!

    private fun folderOf(name: String, files: Int): DocumentFile {
        val folder = root().createDirectory(name)!!
        repeat(files) { folder.createFile("image/jpeg", "existing_$it.jpg")!! }
        return folder
    }

    private fun source(name: String, content: String): DocumentFile {
        val folder = root().let { it.findFile("sources") ?: it.createDirectory("sources")!! }
        val file = folder.createFile("image/jpeg", name)!!
        counting.contentResolver.openOutputStream(file.uri)!!.use { it.write(content.toByteArray()) }
        return file
    }

    private fun queriesOfOneCopyInto(dest: DocumentFile, name: String): Int {
        val file = source(name, "photo")
        counting.resetQueries()
        transfer.copyTo(AndroidFileHandle(file), AndroidFileHandle(dest), "copy.jpg")
        return counting.queries
    }

    private fun namesIn(folder: DocumentFile): Set<String> = folder.listFiles().map { it.name.orEmpty() }.toSet()

    @Test
    fun theProviderCallsOfACopyDoNotGrowWithTheFolder() {
        val small = queriesOfOneCopyInto(folderOf("small", SMALL_FOLDER), "a.jpg")
        val large = queriesOfOneCopyInto(folderOf("large", LARGE_FOLDER), "b.jpg")

        assertEquals("a copy into $LARGE_FOLDER files must cost what it costs into $SMALL_FOLDER", small, large)
    }

    // Without this, a change in how DocumentFile talks to its provider could make the test above pass for nothing.
    @Test
    fun theCountSeesOneCallPerFileWhenNamesAreReadOneByOne() {
        val folder = folderOf("control", LARGE_FOLDER)
        counting.resetQueries()

        folder.listFiles().map { it.name }

        assertTrue("read ${counting.queries} times", counting.queries > LARGE_FOLDER)
    }

    @Test
    fun theCopyHasItsFinalNameAndTheBytesOfItsSourceAndLeavesNoPartialFile() {
        val dest = folderOf("dest", SMALL_FOLDER)
        val file = source("a.jpg", "photo bytes")

        val copy = transfer.copyTo(AndroidFileHandle(file), AndroidFileHandle(dest), "copy.jpg")

        assertEquals("copy.jpg", (copy as AndroidFileHandle).documentFile.name)
        assertEquals("photo bytes", String(fs.readBytes(copy)))
        assertTrue("copy.jpg" in namesIn(dest))
        assertEquals(emptyList<String>(), namesIn(dest).filter { it.endsWith(PARTIAL_SUFFIX) })
        assertEquals(SMALL_FOLDER + 1, namesIn(dest).size)
    }

    @Test
    fun aTakenNameIsRefusedAndNothingChanges() {
        val dest = folderOf("dest", 0)
        val taken = dest.createFile("image/jpeg", "copy.jpg")!!
        counting.contentResolver.openOutputStream(taken.uri)!!.use { it.write("kept".toByteArray()) }
        val file = source("a.jpg", "source")

        val refusal = assertThrows(FileAlreadyExistsException::class.java) {
            transfer.copyTo(AndroidFileHandle(file), AndroidFileHandle(dest), "copy.jpg")
        }

        assertEquals("copy.jpg already exists in ${dest.name}", refusal.message)
        assertEquals(setOf("copy.jpg"), namesIn(dest))
        assertEquals("kept", String(fs.readBytes(AndroidFileHandle(dest.findFile("copy.jpg")!!))))
        assertEquals("source", String(fs.readBytes(AndroidFileHandle(file))))
    }

    @Test
    fun aNameTakenInAnotherCaseIsRefusedToo() {
        val dest = folderOf("dest", 0)
        dest.createFile("image/jpeg", "COPY.JPG")!!
        val file = source("a.jpg", "source")

        assertThrows(FileAlreadyExistsException::class.java) {
            transfer.copyTo(AndroidFileHandle(file), AndroidFileHandle(dest), "copy.jpg")
        }

        assertEquals(setOf("COPY.JPG"), namesIn(dest))
    }

    // The viewer's save keeps a backup beside the photo with copyTo, and its tests (and any plain folder) use file:
    // documents, which have no provider to ask.
    @Test
    fun aCopyBetweenPlainFoldersWorksAndRefusesATakenName() {
        val folder = File(base.cacheDir, "plain_copy_${System.nanoTime()}").also { it.mkdirs() }
        try {
            val dest = DocumentFile.fromFile(File(folder, "dest").also { it.mkdirs() })
            val file = DocumentFile.fromFile(File(folder, "a.jpg").also { it.writeText("photo") })
            val plain = AndroidFileTransfer(base)

            val copy = plain.copyTo(AndroidFileHandle(file), AndroidFileHandle(dest), "copy.jpg")

            assertEquals("copy.jpg", (copy as AndroidFileHandle).documentFile.name)
            assertEquals("photo", File(folder, "dest/copy.jpg").readText())
            assertThrows(FileAlreadyExistsException::class.java) {
                plain.copyTo(AndroidFileHandle(file), AndroidFileHandle(dest), "COPY.jpg")
            }
            assertEquals(listOf("copy.jpg"), File(folder, "dest").list()!!.toList())
        } finally {
            folder.deleteRecursively()
        }
    }
}
