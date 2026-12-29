package app.osprey.android.ui

import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import app.osprey.OspreyApplication
import app.osprey.android.filesystem.SafGrant
import app.osprey.jobs.JobOutcome
import app.osprey.jobs.JobState
import app.osprey.navigation.SETTINGS_LABEL
import app.osprey.navigation.TRASH_LABEL
import app.osprey.settings.SETTINGS_LOCKED_MESSAGE
import app.osprey.text.Language
import app.osprey.text.Message
import app.osprey.text.english
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val WAIT_MS = 10_000L
private const val NO_PICKER_MS = 2_000L
private const val HOLD_MS = 60_000L
private const val POLL_MS = 100L
private const val BACK_PRESSES = 5
private const val FIRST = "osprey_instrumented"
private const val SECOND = "osprey_instrumented_second"
private const val PROBE = "Probe"
private const val TRASHED = "IMG_001.jpg"
private const val PREFS = "osprey_config"
private const val KEY = "settings_json"

// Google's and AOSP's folder pickers.
private val PICKERS: Pattern = Pattern.compile(".*documentsui.*")

/**
 * The output folder changed through the real app and the real system folder picker (#172). The app's saved settings
 * are put back afterwards, and both folders are the picker flow's throwaway ones.
 */
@RunWith(AndroidJUnit4::class)
class SettingsPickerInstrumentedTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val app = context.applicationContext as OspreyApplication
    private val device = UiDevice.getInstance(instrumentation)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val release = CountDownLatch(1)
    private var saved: String? = null
    private var picks = false

    @Before
    fun setUp() {
        picks = InstrumentationRegistry.getArguments().getString(SafGrant.PICKER_ARGUMENT) == "1"
        assumeTrue("Pass -e ${SafGrant.PICKER_ARGUMENT} 1 to run this: it uses the system picker.", picks)
        SafGrant.cleanUp(context)
        saved = prefs.getString(KEY, null)
        reload(null)
    }

    @After
    fun tearDown() {
        if (!picks) return
        release.countDown()
        waitFor("the queue to empty") { app.jobs.entries.value.all { it.state is JobState.Finished } }
        app.jobs.entries.value.filter { it.name.english() == PROBE }.forEach { app.jobs.dismiss(it.id) }
        device.pressHome()
        reload(saved)
        SafGrant.cleanUp(context)
        context.getSystemService(NotificationManager::class.java).cancelAll()
    }

    /** Saves [settings] as the app's and has the app load them, with no library open when they hold none. */
    private fun reload(settings: String?) {
        val editor = prefs.edit()
        if (settings == null) editor.remove(KEY) else editor.putString(KEY, settings)
        assertTrue(editor.commit())
        instrumentation.runOnMainSync {
            val state = app.appState
            state.trash.forget()
            state.libraryRoot = null
            state.libraryReference = ""
            state.years = emptyList()
            state.selectedYear = null
            state.showsTrash = false
            state.settingsState.start()
            state.settingsState.setLanguage(Language.ENGLISH) // a first run took the device's language
        }
    }

    private fun waitFor(what: String, done: () -> Boolean) {
        val deadline = System.currentTimeMillis() + WAIT_MS
        while (!done() && System.currentTimeMillis() < deadline) Thread.sleep(POLL_MS)
        assertTrue("timed out waiting for $what", done())
    }

    private fun shown(text: String): UiObject2 {
        val found = device.wait(Until.findObject(By.text(text)), WAIT_MS)
        assertNotNull("'$text' is not on screen", found)
        return found
    }

    private fun click(text: String) {
        shown(text).click()
        device.waitForIdle()
    }

    private fun openFromMenu(entry: String) = SafGrant.openFromMenu(device, entry)

    /** The folder the app's library is, as the picker names it (`primary:<path>`); empty with none. */
    private fun library(): String = app.appState.libraryReference
        .takeIf { it.isNotEmpty() }?.let { DocumentsContract.getTreeDocumentId(Uri.parse(it)) }.orEmpty()

    /** Presses Change and returns the package of the picker it opens. */
    private fun pressChange(): String {
        click("Change")
        val picker = device.wait(Until.findObject(By.pkg(PICKERS)), WAIT_MS)
        assertNotNull("the picker did not open", picker)
        return picker.applicationPackage
    }

    private fun choose(button: String, name: String) {
        SafGrant.chooseInPicker(context, SafGrant.openPicker(context, button), name)
        waitFor("$name to be the library") { library() == "primary:$name" }
    }

    /** One file of the same name in the Trash of the library that is open. */
    private fun trashAFile() {
        val root = DocumentFile.fromTreeUri(context, Uri.parse(app.appState.libraryReference))!!
        val folder = listOf("Trash", "2019", "Dedupe")
            .fold(root) { at, child -> at.findFile(child) ?: at.createDirectory(child)!! }
        val file = folder.createFile("image/jpeg", TRASHED)!!
        context.contentResolver.openOutputStream(file.uri)!!.use { it.write(ByteArray(1)) }
    }

    private fun holdAJob() {
        app.jobs.enqueue(Message.Text(PROBE)) {
            release.await(HOLD_MS, TimeUnit.MILLISECONDS)
            JobOutcome("done")
        }
    }

    private fun tickTheTrash() {
        openFromMenu(TRASH_LABEL)
        click("Select all in this tab")
        shown("1 selected")
    }

    @Test
    fun aFolderPickedWithChangeIsTheNewLibraryAndNothingStaysTicked() {
        choose("Choose folder", FIRST)
        trashAFile()
        tickTheTrash()
        openFromMenu(SETTINGS_LABEL)
        SafGrant.chooseInPicker(context, pressChange(), SECOND)
        waitFor("the second folder") { library() == "primary:$SECOND" }
        trashAFile()

        openFromMenu(TRASH_LABEL)

        shown("Nothing selected")
    }

    @Test
    fun cancellingThePickerKeepsTheFolderAndTheTicks() {
        choose("Choose folder", FIRST)
        trashAFile()
        tickTheTrash()
        openFromMenu(SETTINGS_LABEL)
        val picker = pressChange()

        repeat(BACK_PRESSES) { if (device.hasObject(By.pkg(picker))) device.pressBack().also { device.waitForIdle() } }
        shown("Change")
        openFromMenu(TRASH_LABEL)

        shown("1 selected")
        assertEquals("primary:$FIRST", library())
    }

    @Test
    fun duringAJobChangeOpensNoPicker() {
        choose("Choose folder", FIRST)
        openFromMenu(SETTINGS_LABEL)
        holdAJob()
        shown(SETTINGS_LOCKED_MESSAGE.english())

        click("Change")

        assertFalse(device.wait(Until.hasObject(By.pkg(PICKERS)), NO_PICKER_MS))
        shown(SETTINGS_LOCKED_MESSAGE.english())
        // The same tap once the job is over does open it, so it was the lock that held it back.
        release.countDown()
        assertTrue(device.wait(Until.gone(By.text(SETTINGS_LOCKED_MESSAGE.english())), WAIT_MS))
        pressChange()
        device.pressBack()
    }

    @Test
    fun aJobThatStartsWhileThePickerIsOpenHasThePickRefusedAndItsAccessGivenBack() {
        choose("Choose folder", FIRST)
        openFromMenu(SETTINGS_LABEL)
        val picker = pressChange()
        holdAJob()

        SafGrant.chooseInPicker(context, picker, SECOND)

        shown(SETTINGS_LOCKED_MESSAGE.english())
        assertEquals("primary:$FIRST", library())
        val held = context.contentResolver.persistedUriPermissions
            .map { DocumentsContract.getTreeDocumentId(it.uri) }
        assertEquals(listOf("primary:$FIRST"), held)
    }
}
