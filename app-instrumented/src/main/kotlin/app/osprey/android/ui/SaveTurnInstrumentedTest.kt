package app.osprey.android.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.android.filesystem.AndroidFileHandle
import app.osprey.android.filesystem.AndroidFileSystemRepository
import app.osprey.android.media.AndroidOrientationSource
import app.osprey.filesystem.FileHandle
import app.osprey.history.FileResult
import app.osprey.history.InMemoryJobHistoryStore
import app.osprey.history.RunRecorder
import app.osprey.history.contentStateOf
import app.osprey.media.CaptureRead
import app.osprey.media.ExifOrientation
import app.osprey.media.HeicSamples
import app.osprey.media.MediaMetadataReader
import app.osprey.media.PixelBuffer
import app.osprey.media.HeicTurn
import app.osprey.text.ENGLISH
import app.osprey.text.english
import app.osprey.viewer.TurnSaveResult
import app.osprey.viewer.TurnSaver
import app.osprey.viewer.ViewTurns
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val WAIT_MS = 5_000L
private const val HOLD_MS = 120_000L
private const val JPEG_QUALITY = 90
private const val PNG_QUALITY = 100
private const val SIZE = 8
private const val RED = 0xFFFF0000.toInt()
private const val BLUE = 0xFF0000FF.toInt()
private const val SAVE = "Save turn"
private const val IROT_AFTER_ONE_TURN = 2
private const val IROT_BOX_AND_ASSOCIATION = 10
private val ONE_PIXEL = PixelBuffer(1, 1, intArrayOf(0xFF336699.toInt()))

/**
 * Saving a turn from the Android viewer (#61): the real [MediaPreview] and the real [TurnSaver] over the real
 * [AndroidFileSystemRepository], on JPEGs the test generates in the app's cache folder (so no SAF grant is needed).
 * A fake reader counts how often the photo is decoded, since a saved photo must be read again.
 */
@RunWith(AndroidJUnit4::class)
class SaveTurnInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val orientations = AndroidOrientationSource(context)
    private val repository = AndroidFileSystemRepository(context)
    private val history = InMemoryJobHistoryStore()
    private val turns = ViewTurns(TurnSaver(repository)::save, RunRecorder(history), repository::contentStateOf)
    private val files = mutableListOf<File>()
    private val held = mutableListOf<CountDownLatch>()
    private val decodes = AtomicInteger()

    private val reader = object : MediaMetadataReader {
        override fun readCaptureDate(entry: FileHandle): CaptureRead = CaptureRead.Read(null)

        override fun decodeFrame(entry: FileHandle, maxSide: Int?): PixelBuffer {
            decodes.incrementAndGet()
            return ONE_PIXEL
        }
    }

    @After
    fun tearDown() {
        held.forEach { it.countDown() }
        files.forEach { it.delete() }
    }

    private fun jpeg(name: String, orientation: Int?): AndroidFileHandle {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val file = File(context.cacheDir, name).also { files += it }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        bitmap.recycle()
        if (orientation != null) {
            val exif = ExifInterface(file.absolutePath)
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            exif.saveAttributes()
        }
        return AndroidFileHandle(DocumentFile.fromFile(file))
    }

    /** [SIZE] square, red on the left half and blue on the right: a quarter turn right puts red on top. */
    private fun png(name: String): AndroidFileHandle {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        for (y in 0 until SIZE) for (x in 0 until SIZE) bitmap.setPixel(x, y, if (x < SIZE / 2) RED else BLUE)
        val file = File(context.cacheDir, name).also { files += it }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
        bitmap.recycle()
        // Found through its folder, like every photo the app lists, so the handle knows its parent.
        return AndroidFileHandle(DocumentFile.fromFile(context.cacheDir).findFile(name) ?: error("no $name"))
    }

    /** One of the hand-built [HeicSamples], written to a file the app lists like any photo. */
    private fun heic(name: String, sample: HeicSamples.Sample): AndroidFileHandle {
        val file = File(context.cacheDir, name).also { files += it }
        file.writeBytes(sample.bytes)
        return AndroidFileHandle(DocumentFile.fromFile(context.cacheDir).findFile(name) ?: error("no $name"))
    }

    private fun bytesOf(name: String): ByteArray = File(context.cacheDir, name).readBytes()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Saves one turn the way the viewer does, and checks the run it left in the History against the file (#79). */
    private fun assertSavedAndRecorded(handle: AndroidFileHandle, name: String) {
        val original = bytesOf(name)
        turns.turn(handle, 1)

        turns.save(handle, name)

        val record = history.runs().single().files.single()
        assertEquals(FileResult.Done, record.result)
        assertEquals(sha256(original), record.before?.hash)
        assertEquals(sha256(bytesOf(name)), record.after?.hash)
        assertNotEquals(record.before?.hash, record.after?.hash)
        assertEquals(original.size.toLong(), record.before?.size)
        assertEquals(bytesOf(name).size.toLong(), record.after?.size)
    }

    @Test
    fun aSavedJpegTurnIsRecordedWithTheHashAndSizeOfTheFileBeforeAndAfter() {
        assertSavedAndRecorded(jpeg("recorded.jpg", ExifInterface.ORIENTATION_ROTATE_90), "recorded.jpg")
    }

    @Test
    fun aSavedPngTurnIsRecordedWithTheHashAndSizeOfTheFileBeforeAndAfter() {
        assertSavedAndRecorded(png("recorded.png"), "recorded.png")
    }

    @Test
    fun aSavedHeicTurnIsRecordedWithTheHashAndSizeOfTheFileBeforeAndAfter() {
        assertSavedAndRecorded(heic("recorded.heic", HeicSamples.plain), "recorded.heic")
    }

    private fun showViewer(handle: AndroidFileHandle, name: String, viewTurns: ViewTurns = turns) {
        composeRule.setContent {
            MediaPreview(
                reader, viewTurns, handle, name, checked = false, checkLabel = "Keep",
                onCheckedChange = {}, onClose = {},
            )
        }
        waitFor { decodes.get() >= 1 }
    }

    private fun waitFor(condition: () -> Boolean) = composeRule.waitUntil(timeoutMillis = WAIT_MS, condition)

    private fun waitForText(text: String) = waitFor {
        composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun rotateRight() = composeRule.onNodeWithContentDescription("Rotate right").performClick()

    @Test
    fun saveIsOffUntilThePhotoIsTurned() {
        showViewer(jpeg("upright.jpg", ExifInterface.ORIENTATION_NORMAL), "upright.jpg")

        composeRule.onNodeWithContentDescription(SAVE).assertIsNotEnabled()

        rotateRight()

        composeRule.onNodeWithContentDescription(SAVE).assertIsEnabled()
    }

    @Test
    fun savingWritesTheTurnIntoTheFileAndReloadsThePhoto() {
        val handle = jpeg("turn.jpg", ExifInterface.ORIENTATION_NORMAL)
        showViewer(handle, "turn.jpg")
        val decodedBefore = decodes.get()

        rotateRight()
        composeRule.onNodeWithContentDescription(SAVE).performClick()

        waitFor { orientations.orientationOf(handle) == ExifOrientation.ROTATE_90 }
        waitFor { decodes.get() > decodedBefore }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(SAVE).assertIsNotEnabled()
        assertEquals(0, turns.turnsOf(handle))
        assertEquals(1, turns.revisionOf(handle))
    }

    @Test
    fun aTurnedFormatThatCannotBeSavedSaysWhy() {
        showViewer(jpeg("really-a-jpeg-named-gif.gif", ExifInterface.ORIENTATION_NORMAL), "photo.gif")

        rotateRight()

        waitForText(TurnSaver.UNSUPPORTED_FORMAT.english())
        composeRule.onNodeWithContentDescription(SAVE).assertIsNotEnabled()
    }

    @Test
    fun aTurnedHeicIsSavedInPlaceAndReloaded() {
        val sample = HeicSamples.rotated
        val handle = heic("turn.heic", sample)
        showViewer(handle, "turn.heic")
        val decodedBefore = decodes.get()

        rotateRight()
        composeRule.onNodeWithContentDescription(SAVE).performClick()

        waitFor { bytesOf("turn.heic")[sample.irotAt!!].toInt() == IROT_AFTER_ONE_TURN }
        waitFor { decodes.get() > decodedBefore }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(SAVE).assertIsNotEnabled()
        assertEquals(sample.bytes.size, bytesOf("turn.heic").size)
        assertEquals(0, turns.turnsOf(handle))
        assertEquals(1, turns.revisionOf(handle))
    }

    @Test
    fun aHeicWithNoRotationGainsOne() {
        val handle = heic("plain.heic", HeicSamples.plain)
        showViewer(handle, "plain.heic")
        val decodedBefore = decodes.get()

        rotateRight()
        composeRule.onNodeWithContentDescription(SAVE).performClick()

        waitFor { bytesOf("plain.heic").size == HeicSamples.plain.bytes.size + IROT_BOX_AND_ASSOCIATION }
        waitFor { decodes.get() > decodedBefore }
        composeRule.waitForIdle()
        assertEquals(0, turns.turnsOf(handle))
    }

    @Test
    fun theNoteAboutAnExifWithoutOrientationStaysUnderTheButtonUntilTheNextTurn() {
        val handle = heic("note.heic", HeicSamples.exifWithoutOrientation)
        showViewer(handle, "note.heic")

        rotateRight()
        composeRule.onNodeWithContentDescription(SAVE).performClick()

        waitForText(HeicTurn.EXIF_NOTE.english())
        composeRule.waitForIdle()
        assertEquals(0, turns.turnsOf(handle))
        assertTrue(composeRule.onAllNodesWithText(HeicTurn.EXIF_NOTE.english()).fetchSemanticsNodes().isNotEmpty())

        rotateRight()

        waitFor { composeRule.onAllNodesWithText(HeicTurn.EXIF_NOTE.english()).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun savingATurnedPngRewritesItAndReloadsThePhoto() {
        val handle = png("turn.png")
        showViewer(handle, "turn.png")
        val decodedBefore = decodes.get()

        rotateRight()
        composeRule.onNodeWithContentDescription(SAVE).performClick()

        waitFor { decodes.get() > decodedBefore }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(SAVE).assertIsNotEnabled()
        val saved = BitmapFactory.decodeFile(files.last().absolutePath)
        assertEquals(RED, saved.getPixel(0, 0))
        assertEquals(BLUE, saved.getPixel(0, SIZE - 1))
        assertEquals(0, turns.turnsOf(handle))
        assertEquals(1, turns.revisionOf(handle))
        assertEquals(listOf("turn.png"), context.cacheDir.list().orEmpty().filter { it.startsWith("turn.png") })
    }

    @Test
    fun aRefusedSaveShowsItsMessageAndKeepsTheTurn() {
        val handle = jpeg("untagged.jpg", null)
        showViewer(handle, "untagged.jpg")

        rotateRight()
        composeRule.onNodeWithContentDescription(SAVE).performClick()

        waitForText(TurnSaver.NO_ORIENTATION_TAG.english())
        composeRule.onNodeWithContentDescription(SAVE).assertIsEnabled()
        assertTrue(turns.turnsOf(handle) == 1)
    }

    /** A [ViewTurns] whose saver waits for [release], then answers [outcome]: a stand-in for a big PNG. */
    private fun heldTurns(release: CountDownLatch, outcome: () -> TurnSaveResult): ViewTurns {
        held += release
        return ViewTurns(
            saveTurn = { _, _, _ ->
                release.await(HOLD_MS, TimeUnit.MILLISECONDS)
                outcome()
            },
        )
    }

    private fun indicatorShown() =
        composeRule.onAllNodesWithText(ENGLISH.get("turn.saving")).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun aSaveInProgressShowsItsProgressAndGivesItUpWhenDone() {
        val release = CountDownLatch(1)
        val handle = jpeg("held.jpg", ExifInterface.ORIENTATION_NORMAL)
        val held = heldTurns(release) { TurnSaveResult.Saved }
        showViewer(handle, "held.jpg", held)
        assertTrue(!indicatorShown())

        rotateRight()
        composeRule.onNodeWithContentDescription(SAVE).performClick()

        waitFor { indicatorShown() }
        composeRule.onNodeWithContentDescription(SAVE).assertIsNotEnabled()
        release.countDown()
        waitFor { !indicatorShown() }
        assertEquals(0, held.turnsOf(handle))
    }

    @Test
    fun aFailedSaveGivesUpTheIndicatorAndSaysWhy() {
        val release = CountDownLatch(1)
        val handle = jpeg("failing.jpg", ExifInterface.ORIENTATION_NORMAL)
        showViewer(handle, "failing.jpg", heldTurns(release) { error("disk gone") })

        rotateRight()
        composeRule.onNodeWithContentDescription(SAVE).performClick()
        waitFor { indicatorShown() }
        release.countDown()

        waitFor { !indicatorShown() }
        waitForText("Could not save the turn: disk gone")
        composeRule.onNodeWithContentDescription(SAVE).assertIsEnabled()
    }

    @Test
    fun reopeningTheViewerInTheMiddleOfASaveStillShowsItAndCannotSaveTwice() {
        val release = CountDownLatch(1)
        val handle = jpeg("reopened.jpg", ExifInterface.ORIENTATION_NORMAL)
        val held = heldTurns(release) { TurnSaveResult.Saved }
        val open = mutableStateOf(true)
        composeRule.setContent {
            if (open.value) {
                MediaPreview(
                    reader, held, handle, "reopened.jpg", checked = false, checkLabel = "Keep",
                    onCheckedChange = {}, onClose = {},
                )
            }
        }
        waitFor { decodes.get() >= 1 }
        rotateRight()
        composeRule.onNodeWithContentDescription(SAVE).performClick()
        waitFor { indicatorShown() }

        open.value = false
        composeRule.waitForIdle()
        open.value = true

        waitFor { indicatorShown() }
        composeRule.onNodeWithContentDescription(SAVE).assertIsNotEnabled()
        release.countDown()
        waitFor { held.savingNow.value.isEmpty() }
    }
}
