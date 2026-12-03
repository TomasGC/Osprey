package app.osprey.android.filesystem

import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.actions.reorg.DuplicateChoice
import app.osprey.actions.reorg.DuplicateSide
import app.osprey.actions.reorg.ReorgDuplicate
import app.osprey.actions.reorg.ReorgPlan
import app.osprey.actions.reorg.ReorgPlanner
import app.osprey.jobs.NoJobControl
import app.osprey.media.FakeMediaMetadataReader
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val SMALL_TRASH = 10
private const val LARGE_TRASH = 60
private const val MORE_PAIRS = 3
private const val YEAR = "2018"

/**
 * What setting duplicates aside costs through the real Storage Access Framework (#163): each further file of a run must
 * cost the same number of provider queries however many files the Trash already holds. The first one reads the folder.
 */
@RunWith(AndroidJUnit4::class)
class ReorgTrashCostSafInstrumentedTest {

    private val base = InstrumentationRegistry.getInstrumentation().targetContext
    private val counting = QueryCountingContext(base)
    private val fs = AndroidFileSystemRepository(counting)
    private var testRoot: DocumentFile? = null

    @Before
    fun setUp() {
        testRoot = SafGrant.workFolder(base, "osprey_reorg_trash_cost_test")
        assumeTrue(SafGrant.SKIP_REASON, testRoot != null)
    }

    @After
    fun tearDown() {
        testRoot?.delete()
    }

    private fun DocumentFile.file(name: String): DocumentFile {
        val file = createFile("image/jpeg", name)!!
        counting.contentResolver.openOutputStream(file.uri)!!.use { it.write(name.toByteArray()) }
        return file
    }

    private fun side(file: DocumentFile, name: String) =
        DuplicateSide(AndroidFileHandle(file), name, name, name.length.toLong(), null, YEAR)

    /** The queries of setting one side of [pairs] duplicate pairs aside, into a Trash already holding [inTrash]. */
    private fun queries(inTrash: Int, pairs: Int, inLibrary: Boolean): Int {
        val root = DocumentFile.fromTreeUri(counting, testRoot!!.uri)!!
        val work = root.createDirectory("${inTrash}_${pairs}_$inLibrary")!!
        val library = work.createDirectory("Library")!!
        val camera = work.createDirectory("Camera")!!
        val year = library.createDirectory(YEAR)!!
        val trash = library.createDirectory("Trash")!!.createDirectory(YEAR)!!.createDirectory("Reorg")!!
        repeat(inTrash) { trash.createFile("image/jpeg", "old_$it.jpg")!! }
        val choices = (0 until pairs).map {
            val target = side((if (inLibrary) year else camera).file("aside_$it.jpg"), "aside_$it.jpg")
            val other = side(year.file("kept_$it.jpg"), "kept_$it.jpg")
            val (input, kept) = if (inLibrary) other to target else target to other
            val pair = ReorgDuplicate("Camera", input, kept)
            DuplicateChoice(pair, keepInput = inLibrary, keepLibrary = !inLibrary)
        }
        val plan = ReorgPlan(emptyList(), emptyList(), choices.map { it.duplicate }, emptyList(), emptyList())
        val planner = ReorgPlanner(fs, FakeMediaMetadataReader())
        counting.resetQueries()

        val result = planner.apply(plan, AndroidFileHandle(library), choices, NoJobControl)

        assertEquals(pairs, result.trashed)
        return counting.queries
    }

    private fun assertFurtherFilesDoNotGrow(inLibrary: Boolean) {
        fun further(inTrash: Int) = queries(inTrash, MORE_PAIRS, inLibrary) - queries(inTrash, 1, inLibrary)

        assertEquals(
            "with $LARGE_TRASH files in the Trash a further file must cost what it costs with $SMALL_TRASH",
            further(SMALL_TRASH),
            further(LARGE_TRASH),
        )
    }

    @Test
    fun aFurtherLibraryDuplicateDoesNotCostMoreWithAFullerTrash() = assertFurtherFilesDoNotGrow(inLibrary = true)

    @Test
    fun aFurtherInputDuplicateDoesNotCostMoreWithAFullerTrash() = assertFurtherFilesDoNotGrow(inLibrary = false)
}
