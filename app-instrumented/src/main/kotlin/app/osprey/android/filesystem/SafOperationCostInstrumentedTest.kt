package app.osprey.android.filesystem

import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.filesystem.FileAlreadyExistsException
import app.osprey.filesystem.FileHandle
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

/**
 * What a move, a rename and a folder creation cost through the real Storage Access Framework (#162): like a copy
 * (#86), the number of provider calls must not grow with the number of files in the folder.
 */
@RunWith(AndroidJUnit4::class)
class SafOperationCostInstrumentedTest {

    private val base = InstrumentationRegistry.getInstrumentation().targetContext
    private val counting = QueryCountingContext(base)
    private val fs = AndroidFileSystemRepository(counting)
    private var testRoot: DocumentFile? = null

    @Before
    fun setUp() {
        testRoot = SafGrant.workFolder(base, "osprey_operation_cost_test")
        assumeTrue(SafGrant.SKIP_REASON, testRoot != null)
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

    private fun file(folder: DocumentFile, name: String, content: String = name): DocumentFile {
        val file = folder.createFile("image/jpeg", name)!!
        counting.contentResolver.openOutputStream(file.uri)!!.use { it.write(content.toByteArray()) }
        return file
    }

    private fun handle(document: DocumentFile): FileHandle = AndroidFileHandle(document)

    private fun nameOf(handle: FileHandle): String = (handle as AndroidFileHandle).documentFile.name.orEmpty()

    private fun namesIn(folder: DocumentFile): Set<String> = folder.listFiles().map { it.name.orEmpty() }.toSet()

    private fun queriesOf(operation: () -> Unit): Int {
        counting.resetQueries()
        operation()
        return counting.queries
    }

    /** The times [operation] asks the provider for the children of a folder. */
    private fun listingsOf(operation: () -> Unit): Int {
        var listings = 0
        counting.answer = { uri, cursor ->
            if (uri.lastPathSegment == "children") listings++
            cursor
        }
        operation()
        return listings
    }

    // The one query is the name check, which keeps a file from being overwritten: none to find the moved file (#165).
    @Test
    fun aMoveAsksForTheDestinationOnce() {
        val destination = folderOf("destination", SMALL_FOLDER)
        val entry = handle(file(folderOf("source", 0), "a.jpg"))

        assertEquals(1, listingsOf { fs.move(entry, handle(destination)) })
    }

    // The storage's own answer says where the moved file is: it is looked at before the move is called done (#165).
    @Test
    fun aMoveWhoseFileIsNotWhereTheStorageSaysFails() {
        val destination = folderOf("destination", 0)
        val entry = handle(file(folderOf("source", 0), "a.jpg"))
        counting.answerMovesWith { "$it.missing" }

        val failure = assertThrows(IllegalStateException::class.java) { fs.move(entry, handle(destination)) }

        assertEquals("move produced no document", failure.message)
    }

    // One path per move says which folder the file is in, however many files that folder holds (#170).
    @Test
    fun aMoveAsksForThePathOfTheMovedFileOnce() {
        val calls = listOf(SMALL_FOLDER, LARGE_FOLDER).map { files ->
            val destination = folderOf("destination_$files", files)
            val entry = handle(file(folderOf("source_$files", 0), "a.jpg"))
            var paths = 0
            counting.callAnswer = { method, answer ->
                if (method.endsWith("findDocumentPath")) paths++
                answer
            }
            fs.move(entry, handle(destination))
            paths
        }

        assertEquals(listOf(1, 1), calls)
    }

    @Test
    fun anExistingFolderIsAskedForOnce() {
        val parent = folderOf("parent", SMALL_FOLDER)
        parent.createDirectory("2019")!!

        assertEquals(1, listingsOf { fs.createFolder(handle(parent), "2019") })
    }

    @Test
    fun aMovedFileCanBeReplacedRenamedAndMovedBack() {
        val source = folderOf("source", 0)
        val destination = folderOf("destination", 0)
        file(destination, "taken.jpg")
        val moved = fs.move(handle(file(source, "a.jpg", "one")), handle(destination))

        fs.replaceContent(moved, "three".toByteArray())
        val refusal = assertThrows(FileAlreadyExistsException::class.java) { fs.rename(moved, "TAKEN.jpg") }
        val back = fs.move(fs.rename(moved, "b.jpg"), handle(source))

        assertEquals("TAKEN.jpg already exists", refusal.message)
        assertEquals(setOf("b.jpg"), namesIn(source))
        assertEquals(setOf("taken.jpg"), namesIn(destination))
        assertEquals("three", String(fs.readBytes(back)))
    }

    @Test
    fun anExistingFolderStillKnowsItsParent() {
        val parent = folderOf("parent", 0)
        parent.createDirectory("2019")!!
        parent.createDirectory("2020")!!
        val folder = fs.createFolder(handle(parent), "2019")

        val refusal = assertThrows(FileAlreadyExistsException::class.java) { fs.rename(folder, "2020") }

        assertEquals("2020 already exists", refusal.message)
        assertEquals(setOf("2019", "2020"), namesIn(parent))
    }

    /** Runs [operation] with a small folder and with a large one, and requires the same number of calls. */
    private fun assertCostDoesNotGrow(operation: (folder: DocumentFile, other: DocumentFile) -> () -> Unit) {
        val small = queriesOf(operation(folderOf("small", SMALL_FOLDER), folderOf("small_other", 0)))
        val large = queriesOf(operation(folderOf("large", LARGE_FOLDER), folderOf("large_other", 0)))

        assertEquals("with $LARGE_FOLDER files it must cost what it costs with $SMALL_FOLDER", small, large)
    }

    @Test
    fun theProviderCallsOfAMoveDoNotGrowWithTheDestination() = assertCostDoesNotGrow { folder, other ->
        val entry = handle(file(other, "a.jpg"))
        val move = { fs.move(entry, handle(folder)); Unit }
        move
    }

    @Test
    fun theProviderCallsOfAMoveUnderANewNameDoNotGrowWithTheDestination() = assertCostDoesNotGrow { folder, other ->
        val entry = handle(file(other, "a.jpg"))
        val move = { fs.move(entry, handle(folder), "moved.jpg"); Unit }
        move
    }

    @Test
    fun theProviderCallsOfAMoveUnderANewNameDoNotGrowWithTheSource() = assertCostDoesNotGrow { folder, other ->
        val entry = handle(file(folder, "a.jpg"))
        val move = { fs.move(entry, handle(other), "moved.jpg"); Unit }
        move
    }

    // The source folder has the new name, so the file takes a temporary one and is renamed after the move.
    @Test
    fun theProviderCallsOfAMoveThroughATemporaryNameDoNotGrow() = assertCostDoesNotGrow { folder, other ->
        file(other, "moved.jpg")
        val entry = handle(file(other, "a.jpg"))
        val move = { fs.move(entry, handle(folder), "moved.jpg"); Unit }
        move
    }

    @Test
    fun theProviderCallsOfARenameDoNotGrowWithTheFolder() = assertCostDoesNotGrow { folder, _ ->
        val entry = handle(file(folder, "a.jpg"))
        val rename = { fs.rename(entry, "renamed.jpg"); Unit }
        rename
    }

    @Test
    fun theProviderCallsOfANewFolderDoNotGrowWithItsParent() = assertCostDoesNotGrow { folder, _ ->
        val create = { fs.createFolder(handle(folder), "2019"); Unit }
        create
    }

    @Test
    fun theProviderCallsOfAnExistingFolderDoNotGrowWithItsParent() = assertCostDoesNotGrow { folder, _ ->
        folder.createDirectory("2019")!!
        val create = { fs.createFolder(handle(folder), "2019"); Unit }
        create
    }

    @Test
    fun aMovedFileIsTheOneReturnedAndCanBeRenamedAgain() {
        val dest = folderOf("dest", SMALL_FOLDER)
        val source = folderOf("source", 0)

        val same = fs.move(handle(file(source, "a.jpg", "one")), handle(dest))
        val other = fs.move(handle(file(source, "b.jpg", "two")), handle(dest), "c.jpg")

        assertEquals("a.jpg", nameOf(same))
        assertEquals("one", String(fs.readBytes(same)))
        assertEquals("c.jpg", nameOf(other))
        assertEquals("two", String(fs.readBytes(other)))
        assertEquals("again.jpg", nameOf(fs.rename(other, "again.jpg")))
        assertEquals(SMALL_FOLDER + 2, namesIn(dest).size)
        assertEquals(emptySet<String>(), namesIn(source))
    }

    @Test
    fun anExistingFolderIsReturnedAndTakesAMove() {
        val parent = folderOf("parent", 0)
        file(parent.createDirectory("2019")!!, "kept.jpg")

        val folder = fs.createFolder(handle(parent), "2019")
        fs.move(handle(file(parent, "a.jpg")), folder)

        assertEquals(setOf("2019"), namesIn(parent))
        assertEquals(setOf("kept.jpg", "a.jpg"), namesIn(parent.findFile("2019")!!))
    }

    @Test
    fun aFolderWhoseNameAFileHasIsRefused() {
        val parent = folderOf("parent", 0)
        parent.createFile("application/octet-stream", "TRASH")!!

        val refusal = assertThrows(FileAlreadyExistsException::class.java) {
            fs.createFolder(handle(parent), "Trash")
        }

        assertEquals("Trash already exists as a file", refusal.message)
        assertEquals(setOf("TRASH"), namesIn(parent))
    }

    @Test
    fun renameToItsExactOwnNameIsRefused() {
        val folder = folderOf("folder", 0)
        val entry = handle(file(folder, "a.jpg"))

        assertThrows(FileAlreadyExistsException::class.java) { fs.rename(entry, "a.jpg") }

        assertEquals(setOf("a.jpg"), namesIn(folder))
    }

    // Plain file: documents have no provider to ask, and no tree id to ask it with.
    @Test
    fun renameAndCreateFolderWorkInAPlainFolder() {
        val plain = File(base.cacheDir, "plain_operations_${System.nanoTime()}").also { it.mkdirs() }
        try {
            File(plain, "a.jpg").writeText("a")
            File(plain, "b.jpg").writeText("b")
            val local = AndroidFileSystemRepository(base)
            val folder = DocumentFile.fromFile(plain)
            val entry = handle(folder.listFiles().single { it.name == "a.jpg" })

            assertThrows(FileAlreadyExistsException::class.java) { local.rename(entry, "B.JPG") }
            local.rename(entry, "A.jpg")
            local.createFolder(handle(folder), "sub")
            val again = local.createFolder(handle(folder), "SUB")

            assertEquals("sub", nameOf(again))
            assertEquals(setOf("A.jpg", "b.jpg", "sub"), plain.list()!!.toSet())
        } finally {
            plain.deleteRecursively()
        }
    }
}
