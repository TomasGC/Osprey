package app.osprey.android.filesystem

import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.actions.trash.ConflictChoice
import app.osprey.actions.trash.TrashAction
import app.osprey.actions.trash.TrashRestorer
import app.osprey.actions.trash.TrashScanner
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val SMALL_FOLDER = 10
private const val LARGE_FOLDER = 60
private const val MORE_FILES = 3
private const val YEAR = "2018"

/**
 * What a restore costs through the real Storage Access Framework (#163): each further file must cost the same number of
 * provider queries however many files `Replaced`, or the year folder, already holds.
 */
@RunWith(AndroidJUnit4::class)
class RestoreCostSafInstrumentedTest {

    private val base = InstrumentationRegistry.getInstrumentation().targetContext
    private val counting = QueryCountingContext(base)
    private val fs = AndroidFileSystemRepository(counting)
    private var testRoot: DocumentFile? = null

    @Before
    fun setUp() {
        testRoot = SafGrant.workFolder(base, "osprey_restore_cost_test")
        assumeTrue(SafGrant.SKIP_REASON, testRoot != null)
    }

    @After
    fun tearDown() {
        testRoot?.delete()
    }

    private fun DocumentFile.folder(name: String) = createDirectory(name)!!

    private fun DocumentFile.file(name: String) {
        val file = createFile("image/jpeg", name)!!
        counting.contentResolver.openOutputStream(file.uri)!!.use { it.write(name.toByteArray()) }
    }

    private fun DocumentFile.fill(count: Int) = repeat(count) { createFile("image/jpeg", "old_$it.jpg")!! }

    /**
     * The queries of restoring [files] Trash files into a library whose year folder holds [inYear] files and whose
     * `Replaced` folder holds [inReplaced]. With [conflicts] the library holds their names and every Trash copy is
     * kept.
     */
    private fun queries(
        files: Int,
        conflicts: Boolean,
        inYear: Int = 0,
        inReplaced: Int = 0,
    ): Int {
        val root = DocumentFile.fromTreeUri(counting, testRoot!!.uri)!!
        val library = root.folder("${files}_${conflicts}_${inYear}_$inReplaced")
        val year = library.folder(YEAR)
        val trashYear = library.folder("Trash").folder(YEAR)
        val dedupe = trashYear.folder("Dedupe")
        trashYear.folder("Replaced").fill(inReplaced)
        year.fill(inYear)
        repeat(files) {
            dedupe.file("c_$it.jpg")
            if (conflicts) year.file("c_$it.jpg")
        }
        val output = AndroidFileHandle(library)
        val restorer = TrashRestorer(fs)
        val plan = restorer.plan(output, TrashScanner(fs).scan(output).entries(YEAR, TrashAction.DEDUPE))
        counting.resetQueries()

        if (conflicts) {
            assertEquals(files, plan.conflicts.size)
            assertEquals(0, restorer.resolveAll(output, plan.conflicts, ConflictChoice.TRASH_COPY).failures.size)
        } else {
            assertEquals(files, restorer.restore(output, plan).restored)
        }
        return counting.queries
    }

    private fun assertFurtherFilesDoNotGrow(queriesOf: (files: Int, folderSize: Int) -> Int) {
        fun further(size: Int) = queriesOf(MORE_FILES, size) - queriesOf(1, size)

        assertEquals(
            "with $LARGE_FOLDER files there a further file must cost what it costs with $SMALL_FOLDER",
            further(SMALL_FOLDER),
            further(LARGE_FOLDER),
        )
    }

    @Test
    fun aFurtherConflictDoesNotCostMoreWithAFullerReplacedFolder() =
        assertFurtherFilesDoNotGrow { files, size -> queries(files, conflicts = true, inReplaced = size) }

    @Test
    fun aFurtherRestoredFileDoesNotCostMoreWithAFullerYear() =
        assertFurtherFilesDoNotGrow { files, size -> queries(files, conflicts = false, inYear = size) }
}
