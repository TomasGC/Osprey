package app.osprey.android.filesystem

import android.graphics.Bitmap
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.osprey.actions.dates.DatesPlanner
import app.osprey.actions.dedupe.DedupePlanner
import app.osprey.actions.reorg.ReorgPlanner
import app.osprey.actions.reorg.ReorgSource
import app.osprey.actions.trash.TrashLocation
import app.osprey.android.media.AndroidMediaMetadataReader
import app.osprey.android.media.AndroidOrientationSource
import app.osprey.filesystem.BackedUpReplace
import app.osprey.filesystem.FileEntry
import app.osprey.filesystem.FileHandle
import app.osprey.filesystem.FileSystemRepository
import app.osprey.filesystem.failureReason
import app.osprey.media.ExifSamples
import app.osprey.settings.InputMode
import app.osprey.filesystem.FileTimestamps
import app.osprey.history.contentStateOf
import app.osprey.media.ExifOrientation
import app.osprey.viewer.TurnSaveResult
import app.osprey.viewer.TurnSaver
import java.io.IOException
import java.time.Instant
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val WIDE = 64
private const val HIGH = 32
private const val QUALITY = 90

/**
 * Runs [AndroidFileSystemRepository] against a real Storage Access Framework tree on a real
 * device/emulator -- the DoD #13 asks for. The tree grant comes from [SafGrant]: the one this app was
 * given on the device, or one taken from the system picker when the run passes `-e grantViaPicker 1`
 * (CI does); with neither, the tests skip with a clear reason.
 */
@RunWith(AndroidJUnit4::class)
class AndroidFileSystemRepositoryInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val fs = AndroidFileSystemRepository(context)
    private var testRoot: DocumentFile? = null

    @Before
    fun setUp() {
        testRoot = SafGrant.workFolder(context, "osprey_filesystem_instrumented_test")
        assumeTrue(SafGrant.SKIP_REASON, testRoot != null)
    }

    @After
    fun tearDown() {
        testRoot?.delete()
    }

    private fun seedFile(parent: DocumentFile, name: String, content: ByteArray): DocumentFile {
        val doc = parent.createFile("application/octet-stream", name) ?: error("could not create $name")
        context.contentResolver.openOutputStream(doc.uri)?.use { it.write(content) } ?: error(
            "could not open $name for write",
        )
        return doc
    }

    /** The storage provider refuses a removed document with an IllegalArgumentException: a read failure too (#192). */
    @Test
    fun aRangeOfADocumentThatIsGoneIsAnIOException() {
        val doc = seedFile(testRoot!!, "gone.bin", byteArrayOf(1, 2, 3))
        val handle = AndroidFileHandle(doc)
        check(doc.delete()) { "could not delete gone.bin" }

        assertThrows(IOException::class.java) { fs.readRange(handle, 0, 1) }
    }

    @Test
    fun aDocumentRemovedDuringADatesScanIsUnreadable() {
        val doc = seedFile(testRoot!!, "gone_20210503_100000.jpg", byteArrayOf(1, 2, 3))
        val removing = object : FileSystemRepository by fs {
            override fun list(folder: FileHandle): List<FileEntry> =
                fs.list(folder).also { check(doc.delete()) { "could not delete the photo" } }
        }

        val plan = DatesPlanner(removing, AndroidMediaMetadataReader(context)).plan(AndroidFileHandle(testRoot!!))

        assertEquals(listOf("gone_20210503_100000.jpg"), plan.unreadable.map { it.name })
        assertTrue(plan.fixes.isEmpty())
    }

    /** A document that goes while its folder is being compared is listed as unreadable, not a crash (#195, #203). */
    @Test
    fun aDocumentRemovedDuringADedupeScanIsUnreadable() {
        seedFile(testRoot!!, "a.bin", byteArrayOf(1, 2, 3))
        seedFile(testRoot!!, "bb.bin", byteArrayOf(1, 2, 3))
        val doc = seedFile(testRoot!!, "c.bin", byteArrayOf(4, 5, 6))
        val removing = object : FileSystemRepository by fs {
            override fun list(folder: FileHandle): List<FileEntry> =
                fs.list(folder).also { if (doc.exists()) check(doc.delete()) { "could not delete c.bin" } }
        }
        val root = AndroidFileHandle(testRoot!!)

        val plan = DedupePlanner(removing).plan(root, TrashLocation(root, "2021"))

        assertEquals(listOf("c.bin"), plan.unreadable)
        assertEquals(listOf("bb.bin"), plan.moves.map { it.sourceName })
    }

    /** A photo whose start reads but which is gone when its content is compared is unreadable in Reorg (#195, #203). */
    @Test
    fun aDocumentRemovedAfterItsStartWasReadIsUnreadableInAReorgScan() {
        val output = fs.createFolder(AndroidFileHandle(testRoot!!), "library")
        val year = (output as AndroidFileHandle).documentFile.createDirectory("2021") ?: error("no 2021 folder")
        seedFile(year, "IMG_20210503_100000.jpg", ExifSamples.photo("abc"))
        val camera = testRoot!!.createDirectory("camera") ?: error("no camera folder")
        val doc = seedFile(camera, "IMG_20210504_100000.jpg", ExifSamples.photo("abc"))
        seedFile(camera, "IMG_20210505_100000.jpg", ExifSamples.photo("abcd"))
        val removing = object : FileSystemRepository by fs {
            override fun readRange(entry: FileHandle, offset: Long, length: Int): ByteArray =
                fs.readRange(entry, offset, length).also {
                    if ((entry as AndroidFileHandle).documentFile.uri == doc.uri) check(doc.delete()) { "not deleted" }
                }
        }
        val sources = listOf(ReorgSource(AndroidFileHandle(camera), "Camera", InputMode.COPY))

        val plan = ReorgPlanner(removing, AndroidMediaMetadataReader(context)).plan(output, sources)

        assertEquals(listOf("Camera/IMG_20210504_100000.jpg"), plan.unreadable)
        assertEquals(listOf("Camera/IMG_20210505_100000.jpg"), plan.items.map { it.label })
    }

    /** A file removed between the scan and the apply fails that file only, whatever the apply does with it (#192). */
    @Test
    fun everyOperationOnADocumentThatIsGoneFailsAsAFileFailure() {
        val root = AndroidFileHandle(testRoot!!)
        val dest = fs.createFolder(root, "dest")
        val doc = seedFile(testRoot!!, "gone.bin", byteArrayOf(1, 2, 3))
        // Listed, as a scan would have it, so the handle knows the folder a move starts from.
        val handle = fs.list(root).single { it.name == "gone.bin" }.handle
        check(doc.delete()) { "could not delete gone.bin" }
        val operations = mapOf<String, () -> Unit>(
            "readBytes" to { fs.readBytes(handle) },
            "contentHash" to { fs.contentHash(handle) },
            "overwriteAt" to { fs.overwriteAt(handle, 0, byteArrayOf(1)) },
            "replaceContent" to { fs.replaceContent(handle, byteArrayOf(1)) },
            "copyTo" to { fs.copyTo(handle, dest, "copy.bin") },
            "move" to { fs.move(handle, dest, "moved.bin") },
            "rename" to { fs.rename(handle, "renamed.bin") },
            "delete" to { fs.delete(handle) },
        )

        val escaped = operations.mapNotNull { (name, action) ->
            runCatching { checkNotNull(failureReason(action)) { "no failure" } }.exceptionOrNull()
                ?.let { "$name: ${it.javaClass.simpleName}" }
        }

        assertEquals(emptyList<String>(), escaped)
    }

    @Test
    fun everyWriteIntoAFolderThatIsGoneFailsAsAFileFailure() {
        val root = AndroidFileHandle(testRoot!!)
        val dest = fs.createFolder(root, "dest")
        seedFile(testRoot!!, "here.bin", byteArrayOf(1, 2, 3))
        val handle = fs.list(root).single { it.name == "here.bin" }.handle
        check((dest as AndroidFileHandle).documentFile.delete()) { "could not delete dest" }
        val operations = mapOf<String, () -> Unit>(
            "createFolder" to { fs.createFolder(dest, "2021") },
            "copyTo" to { fs.copyTo(handle, dest, "copy.bin") },
            "move" to { fs.move(handle, dest, "moved.bin") },
        )

        val escaped = operations.mapNotNull { (name, action) ->
            runCatching { checkNotNull(failureReason(action)) { "no failure" } }.exceptionOrNull()
                ?.let { "$name: ${it.javaClass.simpleName}" }
        }

        assertEquals(emptyList<String>(), escaped)
    }

    @Test
    fun aReorgApplyCarriesOnPastAFileRemovedSinceTheScan() {
        val root = AndroidFileHandle(testRoot!!)
        val camera = testRoot!!.createDirectory("camera") ?: error("could not create camera")
        val output = fs.createFolder(root, "library")
        val gone = seedFile(camera, "IMG_20210503_100000.jpg", ExifSamples.photo("abc"))
        seedFile(camera, "IMG_20210504_100000.jpg", ExifSamples.photo("abcd"))
        val planner = ReorgPlanner(fs, AndroidMediaMetadataReader(context))
        val sources = listOf(ReorgSource(AndroidFileHandle(camera), "Camera", InputMode.MOVE))
        val plan = planner.plan(output, sources)
        check(gone.delete()) { "could not delete the photo" }

        val result = planner.apply(plan, output)

        assertEquals(listOf("Camera/IMG_20210503_100000.jpg"), result.failures.map { it.label })
        assertEquals(1, result.moved)
    }

    private fun binary(name: String, vararg bytes: Byte): FileHandle =
        AndroidFileHandle(seedFile(testRoot!!, name, bytes))

    private fun jpegWithOrientation(name: String, orientation: Int): DocumentFile {
        val doc = testRoot!!.createFile("image/jpeg", name) ?: error("could not create $name")
        val bitmap = Bitmap.createBitmap(WIDE, HIGH, Bitmap.Config.ARGB_8888)
        context.contentResolver.openOutputStream(doc.uri)?.use {
            bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it)
        }
            ?: error("could not open $name for write")
        context.contentResolver.openFileDescriptor(doc.uri, "rw")?.use { pfd ->
            ExifInterface(pfd.fileDescriptor).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                saveAttributes()
            }
        } ?: error("could not open $name for write")
        return doc
    }

    @Test
    fun sizeIsTheNumberOfBytesOfTheFile() {
        val handle = binary("size.bin", 1, 2, 3, 4, 5)

        assertEquals(5L, fs.size(handle))
    }

    @Test
    fun theContentStateHasTheNameSizeAndSha256OfTheFile() {
        val handle = binary("state.bin", 'a'.code.toByte(), 'b'.code.toByte(), 'c'.code.toByte())

        val state = fs.contentStateOf(handle, "state.bin")

        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", state?.hash)
        assertEquals(3L, state?.size)
        assertEquals("state.bin", state?.name)
    }

    @Test
    fun readRangeReturnsTheBytesFromTheOffsetShorterAtTheEndAndEmptyPastIt() {
        val handle = binary("range.bin", 1, 2, 3, 4, 5, 6)

        assertArrayEquals(byteArrayOf(3, 4, 5), fs.readRange(handle, 2L, 3))
        assertArrayEquals(byteArrayOf(5, 6), fs.readRange(handle, 4L, 100))
        assertArrayEquals(byteArrayOf(), fs.readRange(handle, 10L, 5))
    }

    @Test
    fun overwriteAtReplacesOnlyItsRangeAndKeepsTheSize() {
        val handle = binary("over.bin", 1, 2, 3, 4, 5)

        fs.overwriteAt(handle, 1L, byteArrayOf(9, 8))

        assertArrayEquals(byteArrayOf(1, 9, 8, 4, 5), fs.readBytes(handle))
        assertEquals(5L, fs.list(AndroidFileHandle(testRoot!!)).single { it.name == "over.bin" }.sizeBytes)
    }

    @Test
    fun overwriteAtOutsideTheFileThrowsAndLeavesTheFile() {
        val handle = binary("outside.bin", 1, 2, 3)

        assertThrows(IOException::class.java) { fs.overwriteAt(handle, 2L, byteArrayOf(9, 9)) }

        assertArrayEquals(byteArrayOf(1, 2, 3), fs.readBytes(handle))
    }

    @Test
    fun replaceContentGrowsAndShrinksAFileAndKeepsItsHandle() {
        val handle = binary("replace.bin", 1, 2, 3)
        val bigger = ByteArray(200_000) { it.toByte() }

        fs.replaceContent(handle, bigger)
        assertArrayEquals(bigger, fs.readBytes(handle))
        fs.replaceContent(handle, byteArrayOf(9))
        assertArrayEquals(byteArrayOf(9), fs.readBytes(handle))

        assertEquals(1L, fs.list(AndroidFileHandle(testRoot!!)).single { it.name == "replace.bin" }.sizeBytes)
    }

    @Test
    fun replaceContentLeavesNoBackupBehind() {
        val handle = binary("clean.bin", 1, 2, 3)

        fs.replaceContent(handle, byteArrayOf(4, 5))

        assertEquals(listOf("clean.bin"), fs.list(AndroidFileHandle(testRoot!!)).map { it.name })
    }

    @Test
    fun aWriteThatCutsTheFileShortPutsTheWholeOriginalBack() {
        val original = ByteArray(3_000_000) { (it % 251).toByte() }
        val handle = AndroidFileHandle(seedFile(testRoot!!, "restore.bin", original))
        val replacer = AndroidContentReplacer(context, write = { resolver, target, _ ->
            resolver.openOutputStream((target as AndroidFileHandle).documentFile.uri, "rwt")!!.use { it.write(9) }
            throw IOException("disk full")
        })

        val failure = assertThrows(IOException::class.java) { replacer.replaceContent(handle, byteArrayOf(4)) }

        assertEquals("disk full", failure.message)
        assertArrayEquals(original, fs.readBytes(handle))
        assertEquals(listOf("restore.bin"), fs.list(AndroidFileHandle(testRoot!!)).map { it.name })
    }

    @Test
    fun aCopyThatCannotBeReadNeverEmptiesTheFile() {
        val handle = binary("unread.bin", 1, 2, 3)
        val replacer = AndroidContentReplacer(context, write = { _, _, _ ->
            testRoot!!.listFiles().single { BackedUpReplace.BACKUP_MARKER in it.name.orEmpty() }.delete()
            throw IOException("disk full")
        })

        val failure = assertThrows(IOException::class.java) { replacer.replaceContent(handle, byteArrayOf(4)) }

        assertTrue(failure.message.orEmpty().startsWith(BackedUpReplace.KEPT_AS))
        assertArrayEquals(byteArrayOf(1, 2, 3), fs.readBytes(handle))
    }

    @Test
    fun replaceContentOfADeletedFileThrowsAndCreatesNothing() {
        val handle = binary("gone.bin", 1, 2, 3)
        fs.delete(handle)

        assertThrows(Exception::class.java) { fs.replaceContent(handle, byteArrayOf(4)) }

        assertEquals(emptyList<String>(), fs.list(AndroidFileHandle(testRoot!!)).map { it.name })
    }

    @Test
    fun aSavedTurnIsReadBackAndChangesOneByteInPlace() {
        val handle = AndroidFileHandle(jpegWithOrientation("turn.jpg", ExifInterface.ORIENTATION_NORMAL))
        val before = fs.readBytes(handle)

        assertEquals(TurnSaveResult.Saved, TurnSaver(fs).save(handle, "turn.jpg", 1))

        val after = fs.readBytes(handle)
        assertEquals(before.size, after.size)
        assertEquals(1, before.indices.count { before[it] != after[it] })
        assertEquals(ExifOrientation.ROTATE_90, AndroidOrientationSource(context).orientationOf(handle))
        assertEquals(listOf("turn.jpg"), fs.list(AndroidFileHandle(testRoot!!)).map { it.name })
    }

    @Test
    fun fullLifecycleAgainstARealSafTree() {
        val root = testRoot!!
        val rootHandle = AndroidFileHandle(root)
        seedFile(root, "a.bin", byteArrayOf(1, 2, 3))
        seedFile(root, "b.bin", byteArrayOf(4, 5, 6, 7))

        val listed = fs.list(rootHandle).associateBy { it.name }
        assertEquals(setOf("a.bin", "b.bin"), listed.keys)
        assertEquals(3L, listed.getValue("a.bin").sizeBytes)
        assertEquals(byteArrayOf(1, 2, 3).toList(), fs.readBytes(listed.getValue("a.bin").handle).toList())

        val renamed = fs.rename(listed.getValue("a.bin").handle, "a_renamed.bin")
        assertEquals(setOf("a_renamed.bin", "b.bin"), fs.list(rootHandle).map { it.name }.toSet())

        val subfolder = fs.createFolder(rootHandle, "sub")
        assertTrue(fs.list(rootHandle).any { it.name == "sub" && it.isDirectory })

        val movedHandle = fs.move(renamed, subfolder, "moved.bin")
        assertEquals(setOf("b.bin", "sub"), fs.list(rootHandle).map { it.name }.toSet())
        assertEquals(listOf("moved.bin"), fs.list(subfolder).map { it.name })
        assertEquals(byteArrayOf(1, 2, 3).toList(), fs.readBytes(movedHandle).toList())

        val beforeTimestamps = fs.readTimestamps(movedHandle)
        assertNull(beforeTimestamps.created)
        fs.writeTimestamps(movedHandle, FileTimestamps(modified = Instant.parse("2020-01-01T00:00:00Z")))
        // Confirmed no-op on scoped storage (#13): writing never throws, and never changes anything.
        assertEquals(beforeTimestamps, fs.readTimestamps(movedHandle))

        fs.deleteEmptyFolder(fs.createFolder(rootHandle, "empty"))
        assertEquals(setOf("b.bin", "sub"), fs.list(rootHandle).map { it.name }.toSet())
    }
}
