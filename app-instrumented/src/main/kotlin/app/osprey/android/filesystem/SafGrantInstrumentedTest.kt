package app.osprey.android.filesystem

import android.os.Environment
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SafGrantInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun theFolderPickerGivesTheAppANewWritableGrant() {
        // Only with the flag: the picker flow adds a grant and a folder to the device, a phone's own are left alone.
        assumeTrue(
            "Pass -e ${SafGrant.PICKER_ARGUMENT} 1 to run this: it takes a new grant from the system picker.",
            InstrumentationRegistry.getArguments().getString(SafGrant.PICKER_ARGUMENT) == "1",
        )

        val grant = SafGrant.grantFromPicker(context)

        val folder = DocumentFile.fromTreeUri(context, grant.uri)
        assertTrue("the granted tree is not a folder", folder != null && folder.isDirectory)
        assertTrue("the granted tree is not writable", folder!!.canWrite())
    }

    @Test
    fun theFlowAlwaysTakesTheSameFolder() {
        assumeTrue(
            "Pass -e ${SafGrant.PICKER_ARGUMENT} 1 to run this: it takes a new grant from the system picker.",
            InstrumentationRegistry.getArguments().getString(SafGrant.PICKER_ARGUMENT) == "1",
        )

        val first = SafGrant.grantFromPicker(context)
        val second = SafGrant.grantFromPicker(context)

        assertEquals("primary:osprey_instrumented", DocumentsContract.getTreeDocumentId(first.uri))
        assertEquals(first.uri, second.uri)
    }

    @Test
    fun aLeftoverFolderIsTakenAgainAndEmptiedBeforeUse() {
        // A folder whose access was lost: in a work profile only a new grant can reach it. Here the shell could
        // remove it first, so the flow is told not to tidy.
        assumeTrue(
            "Pass -e ${SafGrant.PICKER_ARGUMENT} 1 to run this: it takes a new grant from the system picker.",
            InstrumentationRegistry.getArguments().getString(SafGrant.PICKER_ARGUMENT) == "1",
        )
        assumeTrue(SKIP_NOT_SHARED, SafGrant.sharesStorageWithShell)
        SafGrant.cleanUp(context)
        val staged = StagedPaths(UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()))
        val file = staged.file("/sdcard/osprey_instrumented/left_over.txt")
        val nested = staged.file("/sdcard/osprey_instrumented/old/left_over.txt")

        try {
            val grant = SafGrant.grantFromPicker(context, tidyFirst = false)

            assertEquals("primary:osprey_instrumented", DocumentsContract.getTreeDocumentId(grant.uri))
            assertFalse("still there: $file", staged.exists(file))
            assertFalse("still there: $nested", staged.exists(nested))
        } finally {
            staged.removeAll()
        }
    }

    @Test
    fun theFolderOfAFlowGrantIsRemovedThroughTheGrantItself() {
        // Not through the shell: on a work profile the shell sees another user's storage, not the app's.
        assumeTrue(
            "Pass -e ${SafGrant.PICKER_ARGUMENT} 1 to run this: it takes a new grant from the system picker.",
            InstrumentationRegistry.getArguments().getString(SafGrant.PICKER_ARGUMENT) == "1",
        )
        val grant = SafGrant.grantFromPicker(context)
        val folder = DocumentFile.fromTreeUri(context, grant.uri)!!
        assertTrue("the flow's folder is not there to begin with", folder.exists())

        SafGrant.removeFlowFolders(context, listOf(grant.uri))

        assertFalse("the flow's folder is still there, the grant is still held", folder.exists())
    }

    @Test
    fun cleaningUpStillReleasesAGrantWhoseFolderIsAlreadyGone() {
        // A run that died, or an earlier cleanup, can leave a grant on a folder that no longer exists.
        assumeTrue(
            "Pass -e ${SafGrant.PICKER_ARGUMENT} 1 to run this: it takes a new grant from the system picker.",
            InstrumentationRegistry.getArguments().getString(SafGrant.PICKER_ARGUMENT) == "1",
        )
        assumeTrue(SKIP_NOT_SHARED, SafGrant.sharesStorageWithShell)
        val grant = SafGrant.grantFromPicker(context)
        removeFlowFoldersBehindTheGrantsBack()

        SafGrant.cleanUp(context)

        val held = context.contentResolver.persistedUriPermissions.map { it.uri }
        assertTrue("the grant is still held: $held", grant.uri !in held)
    }

    @Test
    fun aGrantWhoseFolderIsGoneIsPassedOverForANewOne() {
        // Taken for the work folder, it would make every folder test skip while the run still reports OK.
        assumeTrue(
            "Pass -e ${SafGrant.PICKER_ARGUMENT} 1 to run this: it takes a new grant from the system picker.",
            InstrumentationRegistry.getArguments().getString(SafGrant.PICKER_ARGUMENT) == "1",
        )
        assumeTrue(SKIP_NOT_SHARED, SafGrant.sharesStorageWithShell)
        SafGrant.grantFromPicker(context)
        removeFlowFoldersBehindTheGrantsBack()

        val root = SafGrant.root(context)

        assertTrue("no usable folder: $root", root != null && root.isDirectory)
    }

    @Test
    fun aButtonThatOpensNoPickerFailsAtThatStepAndSaysWhatIsOnScreen() {
        // Help opens a dialog: no picker follows, as when a tap is lost.
        val failure = assertThrows(IllegalStateException::class.java) {
            SafGrant.openPicker(context, "Help", By.desc("Help"))
        }

        assertTrue(failure.message, failure.message!!.startsWith("the picker did not open after Help; on screen: "))
    }

    /** The provider is not told, so the grant stays held with nothing under it. */
    private fun removeFlowFoldersBehindTheGrantsBack() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.executeShellCommand("find ${SafGrant.flowFolders(device).joinToString(" ")} -prune -exec rm -rf {} +")
        assertTrue("the folder is still there", SafGrant.flowFolders(device).isEmpty())
    }

    @Test
    fun cleaningUpRemovesTheGrantAndTheFolderTheFlowMade() {
        assumeTrue(
            "Pass -e ${SafGrant.PICKER_ARGUMENT} 1 to run this: it takes a new grant from the system picker.",
            InstrumentationRegistry.getArguments().getString(SafGrant.PICKER_ARGUMENT) == "1",
        )
        val grant = SafGrant.grantFromPicker(context)
        // The app's own view of its storage, which is the right user's in a work profile where the shell's is not.
        val folder = File(
            Environment.getExternalStorageDirectory(),
            DocumentsContract.getTreeDocumentId(grant.uri).substringAfter(':'),
        )
        assertTrue("the app does not see the folder the flow made: $folder", folder.exists())

        SafGrant.cleanUp(context)

        val held = context.contentResolver.persistedUriPermissions.map { it.uri }
        assertTrue("the grant is still held: $held", grant.uri !in held)
        assertFalse("the folder is still there: $folder", folder.exists())
        val left = SafGrant.flowFolders(UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()))
        assertTrue("folders left: $left", left.isEmpty())
    }
}
