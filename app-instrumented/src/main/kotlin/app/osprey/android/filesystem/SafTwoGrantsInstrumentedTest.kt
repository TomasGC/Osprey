package app.osprey.android.filesystem

import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.filesystem.FileHandle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A move between two folders granted one by one (#165): the moved file must be reached through the grant of the folder
 * it is now in. The app moves only inside one library today; the repository's contract does not say so.
 */
@RunWith(AndroidJUnit4::class)
class SafTwoGrantsInstrumentedTest {

    private val base = InstrumentationRegistry.getInstrumentation().targetContext
    private val fs = AndroidFileSystemRepository(base)
    private var testRoot: DocumentFile? = null
    private var secondGrant: Uri? = null

    @Before
    fun setUp() {
        testRoot = SafGrant.workFolder(base, "osprey_two_grants_test")
        assumeTrue(SafGrant.SKIP_REASON, testRoot != null)
        secondGrant = SafGrant.secondGrant(base)
        assumeTrue(SafGrant.SKIP_REASON, secondGrant != null)
    }

    @After
    fun tearDown() {
        testRoot?.delete()
        secondGrant?.let { SafGrant.giveBack(base, it) }
    }

    private fun other() = DocumentFile.fromTreeUri(base, secondGrant!!)!!

    private fun file(name: String, content: String): FileHandle {
        val file = testRoot!!.createFile("image/jpeg", name)!!
        base.contentResolver.openOutputStream(file.uri)!!.use { it.write(content.toByteArray()) }
        return AndroidFileHandle(file)
    }

    private fun namesIn(folder: DocumentFile) = folder.listFiles().map { it.name.orEmpty() }.toSet()

    @Test
    fun aFileMovedIntoAnotherGrantedFolderIsReachedThere() {
        val destination = AndroidFileHandle(other())

        val same = fs.move(file("a.jpg", "one"), destination)
        val renamed = fs.move(file("b.jpg", "two"), destination, "c.jpg")

        assertEquals("one", String(fs.readBytes(same)))
        assertEquals("two", String(fs.readBytes(renamed)))
        fs.rename(same, "d.jpg")
        assertEquals(setOf("c.jpg", "d.jpg"), namesIn(other()))
        assertEquals(emptySet<String>(), namesIn(testRoot!!))
    }
}
