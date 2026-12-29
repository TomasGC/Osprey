package app.osprey.android.filesystem

import android.graphics.Bitmap
import android.graphics.Color
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.android.AndroidAppState
import app.osprey.controllers.ActionTab
import app.osprey.filesystem.FileHandle
import app.osprey.jobs.JobQueue
import app.osprey.jobs.JobState
import app.osprey.media.CaptureRead
import app.osprey.media.MediaMetadataReader
import app.osprey.media.PixelBuffer
import app.osprey.settings.FolderLocation
import app.osprey.settings.FolderSetting
import app.osprey.settings.MediaSettings
import app.osprey.settings.SettingsStore
import app.osprey.text.Language
import app.osprey.viewer.TurnSaveResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val YEAR = "2019"
private const val SCAN_MS = 10_000L

/**
 * A folder listed twice through the real Storage Access Framework gives handles that are equal (#181): the app lists
 * the library again each time it asks for the year, and a scan belongs to the folder it was made in.
 */
@RunWith(AndroidJUnit4::class)
class AndroidFileHandleSafInstrumentedTest {

    private val base = InstrumentationRegistry.getInstrumentation().targetContext
    private val counting = QueryCountingContext(base)
    private val fs = AndroidFileSystemRepository(counting)
    private var testRoot: DocumentFile? = null

    @Before
    fun setUp() {
        testRoot = SafGrant.workFolder(base, "osprey_handle_equality_test")
        assumeTrue(SafGrant.SKIP_REASON, testRoot != null)
        val year = testRoot!!.createDirectory(YEAR)!!
        listOf("IMG_1.jpg", "IMG_2.jpg").forEach { name ->
            val file = year.createFile("image/jpeg", name)!!
            base.contentResolver.openOutputStream(file.uri)!!.use { it.write(name.toByteArray()) }
        }
    }

    @After
    fun tearDown() {
        testRoot?.delete()
    }

    private fun root() = AndroidFileHandle(DocumentFile.fromTreeUri(counting, testRoot!!.uri)!!)

    private object NoSettings : SettingsStore {
        override fun load(): MediaSettings = MediaSettings()

        override fun save(settings: MediaSettings) = Unit

        override fun hasSavedSettings(): Boolean = false
    }

    private fun awaitAll(jobs: JobQueue) {
        runBlocking {
            withTimeout(SCAN_MS) { jobs.entries.first { all -> all.all { it.state is JobState.Finished } } }
        }
    }

    private fun listedFiles(): List<FileHandle> {
        val year = fs.list(root()).single { it.name == YEAR }
        return fs.list(year.handle).sortedBy { it.name }.map { it.handle }
    }

    @Test
    fun theSameFileListedTwiceGivesEqualHandlesWithoutBuildingItsDocument() {
        val first = listedFiles()
        val second = listedFiles()
        counting.resetQueries()

        assertEquals(first, second)
        assertEquals(first.map { it.hashCode() }, second.map { it.hashCode() })
        assertNotEquals(first[0], first[1])
        assertEquals("comparing must not ask the package manager", 0, counting.packageLookups)
    }

    @Test
    fun visualDupesGroupsAreStillThereWhenTheYearIsAskedForAgain() {
        // Every file shows the same picture, so the two of them make one group.
        val reader = object : MediaMetadataReader {
            override fun readCaptureDate(entry: FileHandle): CaptureRead = CaptureRead.Read(null)

            override fun decodeFrame(entry: FileHandle, maxSide: Int?) = PixelBuffer(1, 1, intArrayOf(0))
        }
        val jobs = JobQueue(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val state = AndroidAppState(fs, reader, NoSettings, jobs, { root() }, {}, systemLanguage = Language.ENGLISH)
        state.settingsState.chooseOutput(FolderSetting("a", FolderLocation.of("primary", "a"), "a"))
        state.selectedTab = ActionTab.VISUAL
        state.visual.onScan(state.yearHandle()!!, state.selectedYear)
        awaitAll(jobs)

        assertEquals(1, state.visual.groupsIn(state.yearHandle()!!).size)
    }

    // Colours that change across the width only: turned a quarter, the photo compresses to another size.
    private fun writePng(folder: DocumentFile, name: String) {
        val picture = Bitmap.createBitmap(300, 7, Bitmap.Config.ARGB_8888).apply {
            for (x in 0 until width) for (y in 0 until height) setPixel(x, y, Color.rgb(x % 256, x * 7 % 256, x / 2))
        }
        val file = folder.createFile("image/png", name)!!
        base.contentResolver.openOutputStream(file.uri)!!.use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun visualDupesMovesAPhotoWhoseTurnWasSavedSinceTheScan() {
        val folder = testRoot!!.createDirectory("2020")!!
        listOf("a.png", "b.png").forEach { writePng(folder, it) }
        val reader = object : MediaMetadataReader {
            override fun readCaptureDate(entry: FileHandle): CaptureRead = CaptureRead.Read(null)

            override fun decodeFrame(entry: FileHandle, maxSide: Int?) = PixelBuffer(1, 1, intArrayOf(0))
        }
        val jobs = JobQueue(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val state = AndroidAppState(fs, reader, NoSettings, jobs, { root() }, {}, systemLanguage = Language.ENGLISH)
        state.settingsState.chooseOutput(FolderSetting("a", FolderLocation.of("primary", "a"), "a"))
        state.selectedYear = "2020"
        val year = state.yearHandle()!!
        state.visual.onScan(year, "2020")
        awaitAll(jobs)
        val group = state.visual.groupsIn(year).single()
        val turned = group.members.single { it.name == "b.png" }
        state.viewTurns.turn(turned.handle, 1)
        assertEquals(TurnSaveResult.Saved, state.viewTurns.save(turned.handle, turned.name))
        assertNotEquals("the save changed the size", turned.sizeBytes, fs.size(turned.handle))
        group.keep["a.png"] = true
        group.keep["b.png"] = false

        state.visual.moveUnchecked(year, group)
        awaitAll(jobs)

        assertEquals(listOf("a.png"), fs.list(year).map { it.name })
    }
}
