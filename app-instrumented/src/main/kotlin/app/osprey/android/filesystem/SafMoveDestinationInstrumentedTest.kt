package app.osprey.android.filesystem

import android.os.Bundle
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.filesystem.FileHandle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A move is done only when the file is in the destination folder itself, where the storage can say (#170). The storage
 * is the real one; only what it answers is changed.
 */
@RunWith(AndroidJUnit4::class)
class SafMoveDestinationInstrumentedTest {

    private val base = InstrumentationRegistry.getInstrumentation().targetContext
    private val counting = QueryCountingContext(base)
    private val fs = AndroidFileSystemRepository(counting)
    private var testRoot: DocumentFile? = null

    @Before
    fun setUp() {
        testRoot = SafGrant.workFolder(base, "osprey_move_destination_test")
        assumeTrue(SafGrant.SKIP_REASON, testRoot != null)
    }

    @After
    fun tearDown() {
        testRoot?.delete()
    }

    private fun folder(name: String) = DocumentFile.fromTreeUri(counting, testRoot!!.uri)!!.createDirectory(name)!!

    private fun file(folder: DocumentFile, name: String) = folder.createFile("image/jpeg", name)!!

    private fun handle(document: DocumentFile): FileHandle = AndroidFileHandle(document)

    private fun namesIn(folder: DocumentFile): Set<String> = folder.listFiles().map { it.name.orEmpty() }.toSet()

    /** A file that is there, in the granted folder, but not in the destination: what a move then says it moved. */
    private fun answerMovesWithAFileIn(other: DocumentFile) {
        val elsewhere = file(other, "other.jpg")
        counting.answerMovesWith { DocumentsContract.getDocumentId(elsewhere.uri) }
    }

    private fun answerPathsWith(answer: (Bundle?) -> Bundle?) {
        counting.callAnswer = { method, real -> if (method.endsWith("findDocumentPath")) answer(real) else real }
    }

    @Test
    fun aMoveThatLandsInAnotherFolderFails() {
        val destination = folder("destination")
        val entry = handle(file(folder("source"), "a.jpg"))
        answerMovesWithAFileIn(folder("elsewhere"))

        val failure = assertThrows(IllegalStateException::class.java) { fs.move(entry, handle(destination)) }

        assertEquals("the file is not in destination", failure.message)
    }

    // Below the destination is not in it: a file Flatten should have brought up could still be in its subfolder.
    @Test
    fun aMoveThatLandsInASubfolderOfTheDestinationFails() {
        val destination = folder("destination")
        val entry = handle(file(folder("source"), "a.jpg"))
        answerMovesWithAFileIn(destination.createDirectory("sub")!!)

        val failure = assertThrows(IllegalStateException::class.java) { fs.move(entry, handle(destination)) }

        assertEquals("the file is not in destination", failure.message)
    }

    @Test
    fun aMoveThroughATemporaryNameThatLandsInAnotherFolderSaysWhichNameTheFileKept() {
        val destination = folder("destination")
        val source = folder("source")
        file(source, "moved.jpg")
        val entry = handle(file(source, "a.jpg"))
        answerMovesWithAFileIn(folder("elsewhere"))

        val failure = assertThrows(IllegalStateException::class.java) {
            fs.move(entry, handle(destination), "moved.jpg")
        }

        val temporary = namesIn(destination).single()
        assertEquals("moved, but kept the name $temporary: the file is not in destination", failure.message)
    }

    @Test
    fun aMoveSucceedsWhereTheProviderGivesNoPaths() =
        assertMoveSucceeds { throw UnsupportedOperationException("findDocumentPath not supported.") }

    @Test
    fun aMoveSucceedsWhereThePathDoesNotReachAFolder() = assertMoveSucceeds { real ->
        real?.apply { putParcelable("result", DocumentsContract.Path(null, listOf("only"))) }
    }

    // The file goes once it has been seen, so the storage itself fails to find its path.
    @Test
    fun aMoveSucceedsWhereThePathCannotBeFound() {
        val entry = handle(file(folder("source"), "a.jpg"))
        val destination = folder("destination")
        var deleted = false
        counting.answer = { uri, cursor ->
            if (uri.lastPathSegment?.endsWith("destination/a.jpg") == true) {
                deleted = DocumentsContract.deleteDocument(base.contentResolver, uri)
            }
            cursor
        }

        fs.move(entry, handle(destination))

        assertTrue("the file was not deleted before the path was asked", deleted)
    }

    /** With the path answered by [answer], the existence check alone says the move is done. */
    private fun assertMoveSucceeds(answer: (Bundle?) -> Bundle?) {
        val destination = folder("destination")
        val entry = handle(file(folder("source"), "a.jpg"))
        answerPathsWith(answer)

        fs.move(entry, handle(destination))

        assertEquals(setOf("a.jpg"), namesIn(destination))
    }
}
