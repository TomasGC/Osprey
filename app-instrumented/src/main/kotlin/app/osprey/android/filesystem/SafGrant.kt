package app.osprey.android.filesystem

import android.content.Context
import android.content.Intent
import android.content.UriPermission
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import app.osprey.navigation.MENU_LABEL
import app.osprey.navigation.SETTINGS_LABEL
import java.io.File
import java.util.regex.Pattern

private const val QUICK_MS = 2_000L
private const val WAIT_MS = 10_000L
private const val GRANT_POLL_MS = 250L
private const val STALE_RETRIES = 3
private const val SETTLE_MS = 200L

// The picker's own ids, the same in Google's and AOSP's DocumentsUI; only the package prefix differs.
private const val NEW_FOLDER_ID = "option_menu_create_dir"
private const val DIALOG_TITLE_ID = "alertTitle"
private const val BREADCRUMB_ID = "breadcrumb_text"
private const val ROOTS_LIST_ID = "roots_list"
private const val ROOT_TITLE_ID = "android:id/title"
private const val IMAGE_BUTTON = "android.widget.ImageButton"
private const val ROOT_SUMMARY_ID = "android:id/summary"

// Android 10's picker has no path bar to reach the storage root with, keeps New folder in its menu, where it has no id
// of its own, and is already inside a folder it has just made.
private const val NEW_FOLDER_LABEL = "menu_create_dir"
private val isOldPicker = Build.VERSION.SDK_INT < Build.VERSION_CODES.R

// The one folder the picker flow works in. Folders numbered after it, left by earlier versions, are removed too.
private const val FOLDER_NAME = "osprey_instrumented"
private const val NUMBERED_PREFIX = "${FOLDER_NAME}_"
// A second folder granted beside the flow's, for a test of two grants. Its name is one [cleanUp] removes.
private const val SECOND_FOLDER_NAME = "${NUMBERED_PREFIX}second"
private const val STORAGE_ROOT = "/sdcard"
private const val PER_USER_RANGE = 100_000

/** Why a test that stages folders through the shell is skipped in a work profile. */
internal const val SKIP_NOT_SHARED = "The shell does not see this user's storage (a work profile): nothing to stage."
private const val VOLUMES_ROOT = "/storage"
private val NOT_VOLUMES = setOf("emulated", "self")
// Arguments of `find`: no shell reads them, so the parentheses and the pattern reach it as typed.
private const val FOLDER_MATCH = "( -name $FOLDER_NAME -o -name $NUMBERED_PREFIX* )"

// Positive button of the picker's bottom bar (USE THIS FOLDER) and of its dialogs (OK, ALLOW), whatever the language.
private const val POSITIVE_BUTTON = "android:id/button1"

/**
 * The folder the SAF tests work in. A persisted read+write grant already on the device is reused (a phone's
 * one-time manual grant). With none, `-e grantViaPicker 1` makes the app ask for one: menu -> Settings -> Add folder ->
 * the system picker -> [FOLDER_NAME], made when it is not there -> Use this folder -> Allow, the way a person does
 * it; the folder is then emptied. With neither, null
 * (the tests skip). The picker is driven by resource ids, and where there is none by its own text resource, so the
 * phone's language does not matter.
 */
object SafGrant {
    const val PICKER_ARGUMENT = "grantViaPicker"
    const val SKIP_REASON = "No folder grant on this device: open the app once, Add folder, Allow " +
        "(or run with -e $PICKER_ARGUMENT 1 to get one from the picker)."

    /**
     * A new throwaway folder under the granted tree, or null when there is no grant (the caller skips). The prefix
     * must not be the picker flow's: [cleanUp] removes every folder named after it, wherever it is.
     */
    fun workFolder(context: Context, prefix: String): DocumentFile? {
        require(!isFlowName(prefix)) { "$prefix is the picker flow's folder name, which cleanUp removes" }
        return root(context)?.let {
            it.createDirectory("${prefix}_${System.currentTimeMillis()}")
                ?: error("could not create a throwaway test folder under the granted tree")
        }
    }

    fun root(context: Context): DocumentFile? {
        val granted = grant(context) ?: askForOne(context)
        return granted?.let { DocumentFile.fromTreeUri(context, it.uri) }
    }

    /** A grant on a folder that is gone is not one: taking it would skip the folder tests instead of asking anew. */
    private fun grant(context: Context): UriPermission? =
        context.contentResolver.persistedUriPermissions.firstOrNull {
            it.isReadPermission && it.isWritePermission &&
                DocumentFile.fromTreeUri(context, it.uri)?.isDirectory == true
        }

    private fun askForOne(context: Context): UriPermission? =
        if (picksFolders()) grantFromPicker(context) else null

    private fun picksFolders() = InstrumentationRegistry.getArguments().getString(PICKER_ARGUMENT) == "1"

    /** A grant on a second folder, beside the one already held; null without `-e grantViaPicker 1`. */
    fun secondGrant(context: Context): Uri? =
        if (!picksFolders()) null else grantFromPicker(context, tidyFirst = false, name = SECOND_FOLDER_NAME).uri

    /** Removes the folder behind a grant of the flow's and gives the access back. */
    fun giveBack(context: Context, tree: Uri) {
        removeFlowFolders(context, flowTrees(listOf(tree)))
        if (tree in held(context)) release(context, tree)
    }

    /**
     * Takes a new grant from the system picker, through the app's own Add folder button; fails loudly if it can't.
     * With [onVolume] the folder is on the removable volume instead of the shared storage. A folder left there is
     * taken again and emptied: the access that reaches it may be the only way left to do so. [tidyFirst] is off only
     * for the test of that case.
     */
    fun grantFromPicker(
        context: Context,
        onVolume: Boolean = false,
        tidyFirst: Boolean = true,
        name: String = FOLDER_NAME,
    ): UriPermission {
        if (tidyFirst) cleanUp(context) // a run that died leaves its folder and grant behind
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val before = context.contentResolver.persistedUriPermissions.map { it.uri }.toSet()
        chooseInPicker(context, openPicker(context, "Add folder"), name, onVolume)
        val deadline = System.currentTimeMillis() + WAIT_MS
        while (newGrant(context, before) == null && System.currentTimeMillis() < deadline) Thread.sleep(GRANT_POLL_MS)
        val grant = newGrant(context, before)
            ?: error("the picker flow ended without a grant; on screen: ${onScreen(device)}")
        requireFlowFolder(context, grant.uri, name)
        empty(context, grant.uri)
        return grant
    }

    /** Starts the app, opens its Settings and presses [button] (found by [selector]); returns the picker it opens. */
    fun openPicker(context: Context, button: String, selector: BySelector = By.text(button)): String {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val picker = pickerPackage(device)
        context.startActivity(
            context.packageManager.getLaunchIntentForPackage(context.packageName)!!
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        openFromMenu(device, SETTINGS_LABEL)
        click(device, selector)
        check(device.wait(Until.hasObject(By.pkg(picker)), WAIT_MS)) {
            "the picker did not open after $button; on screen: ${onScreen(device)}"
        }
        return picker
    }

    /**
     * Opens the app's menu and takes the entry a screen reader names [entry]: an icon with no word beside it (#175).
     * The menu slides in, and a tap on it may not reach the entry (seen on a Galaxy S9+: the menu stayed open and
     * nothing changed): the entry is tapped once it stays put, and tapped again while the menu is still open.
     */
    fun openFromMenu(device: UiDevice, entry: String) {
        click(device, By.desc(MENU_LABEL))
        repeat(STALE_RETRIES) {
            retrying(device, entry) { tapOnceStill(device, entry) }
            if (device.wait(Until.gone(By.desc(entry)), QUICK_MS)) return
        }
        error("the menu did not close after $entry; on screen: ${onScreen(device)}")
    }

    private fun tapOnceStill(device: UiDevice, entry: String) {
        var node = find(device, By.desc(entry)) ?: error("no $entry in the menu; on screen: ${onScreen(device)}")
        var bounds = node.visibleBounds
        do {
            val before = bounds
            Thread.sleep(SETTLE_MS)
            node = device.findObject(By.desc(entry)) ?: error("$entry left the menu")
            bounds = node.visibleBounds
        } while (bounds != before)
        node.click()
    }

    /** In the picker [openPicker] opened: takes the folder [name], made when it is not there, and allows it. */
    fun chooseInPicker(context: Context, picker: String, name: String = FOLDER_NAME, onVolume: Boolean = false) {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        // The picker opens where it was last left: go to the storage root, so the folder is made there.
        if (onVolume) openRemovableVolume(device, picker) else openSharedStorage(device, picker)
        if (folderIsThere(device, onVolume, name)) {
            click(device, By.text(name))
            device.waitForIdle()
        } else {
            makeFolder(context, device, picker, name)
        }
        click(device, By.res(POSITIVE_BUTTON))
        device.wait(Until.hasObject(By.res(picker, DIALOG_TITLE_ID)), WAIT_MS)
        click(device, By.res(POSITIVE_BUTTON))
    }

    /** Asked of the app's own view of the storage, which is the right user's in a work profile too. */
    private fun folderIsThere(device: UiDevice, onVolume: Boolean, name: String): Boolean {
        val storage = if (onVolume) removableVolumes(device).lastOrNull()?.let(::File)
        else Environment.getExternalStorageDirectory()
        return storage != null && File(storage, name).isDirectory
    }

    private fun makeFolder(context: Context, device: UiDevice, picker: String, name: String) {
        openNewFolderDialog(context, device, picker)
        device.wait(Until.findObject(By.clazz("android.widget.EditText")), WAIT_MS).text = name
        click(device, By.res(POSITIVE_BUTTON))
        device.wait(Until.gone(By.res(picker, DIALOG_TITLE_ID)), WAIT_MS)
        if (isOldPicker) {
            // The old picker is already inside the new folder: its name is then the path itself.
            check(device.wait(Until.hasObject(By.text(name)), WAIT_MS)) {
                "the picker did not enter $name; on screen: ${onScreen(device)}"
            }
        } else {
            click(device, By.text(name))
        }
    }

    /** The folder is emptied next: access to any other one is given back, and nothing in it is touched. */
    private fun requireFlowFolder(context: Context, tree: Uri, name: String) {
        val documentId = DocumentsContract.getTreeDocumentId(tree)
        if (mayBeEmptied(documentId, name)) return
        release(context, tree)
        error("the picker gave access to '$documentId' instead of $name")
    }

    private fun empty(context: Context, tree: Uri) {
        val folder = DocumentFile.fromTreeUri(context, tree) ?: error("no folder behind $tree")
        folder.listFiles().forEach { check(it.delete()) { "could not remove ${it.name} from the test folder" } }
    }

    private fun release(context: Context, tree: Uri) {
        context.contentResolver.releasePersistableUriPermission(
            tree,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
    }

    /**
     * Removes what the picker flow leaves behind: its grants (read from the tree id,
     * `primary:osprey_instrumented`, or deeper when the picker was left in a folder of the flow's)
     * and its folders on the shared storage and the removable volumes, at any depth. Another grant or folder is
     * never touched, so a phone's own grant stays. Runs before each picker flow and when the run ends
     * (`OspreyInstrumentationRunner`).
     */
    fun cleanUp(context: Context) {
        removeFlowFolders(context, flowTrees(held(context)))
        // Removing a folder through its grant revokes the grant: what is left to release is read again.
        flowTrees(held(context)).forEach { release(context, it) }
        if (!sharesStorageWithShell) return
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        // `find` removes what it finds itself: the command is split at spaces, so a path handed back to `rm` would
        // break at a space in a folder name above the flow's (`My Photos/osprey_instrumented_1`) and remove the
        // wrong ones.
        device.executeShellCommand("find ${searchRoots(device)} $FOLDER_MATCH -exec rm -rf {} +")
    }

    /**
     * Removes the folder of each of these flow grants through the grant itself, while it is still held. It works
     * wherever the app can write, a work profile included, where the shell cannot see the app's storage.
     */
    internal fun removeFlowFolders(context: Context, trees: List<Uri>) {
        trees.mapNotNull { DocumentFile.fromTreeUri(context, it) }.forEach { it.delete() }
    }

    /**
     * Whether the shell sees the storage the app writes to: only for the device's first user. In a work profile the
     * shell's `/sdcard` is the personal profile's, so the shell neither finds the app's folders nor may touch it.
     */
    internal val sharesStorageWithShell: Boolean
        get() = Process.myUid() / PER_USER_RANGE == 0

    private fun held(context: Context): List<Uri> =
        context.contentResolver.persistedUriPermissions.map { it.uri }

    /** The granted trees that are the flow's: a folder it made, or one inside such a folder. Nothing else is listed. */
    internal fun flowTrees(granted: List<Uri>): List<Uri> =
        granted.filter { DocumentsContract.isTreeUri(it) && isFlowTree(DocumentsContract.getTreeDocumentId(it)) }

    /**
     * Whether a tree's document id (`primary:<path>`) is, or lies inside, a folder this flow made. Any folder on the
     * path counts, not only the first: a picker left deep makes the flow create its folder inside the last one.
     */
    internal fun isFlowTree(documentId: String): Boolean =
        documentId.substringAfter(':', "").split('/').any(::isFlowName)

    /** Whether a tree is the asked folder itself, at the top of a storage: the only thing the flow may empty. */
    internal fun mayBeEmptied(documentId: String, name: String = FOLDER_NAME): Boolean =
        documentId.substringAfter(':', "") == name

    private fun isFlowName(name: String): Boolean = name == FOLDER_NAME || name.startsWith(NUMBERED_PREFIX)

    /**
     * The full path of every folder this flow made on the shared storage and on the removable volumes, at any depth,
     * the outer ones first. The command runs without a shell, so the name pattern reaches `find` as typed.
     */
    internal fun flowFolders(device: UiDevice): List<String> =
        if (!sharesStorageWithShell) emptyList()
        else device.executeShellCommand("find ${searchRoots(device)} $FOLDER_MATCH")
            .lines().map { it.trim() }.filter { it.isNotEmpty() }

    /** Where to look, as `find` arguments: the shared storage and each removable volume. The slash follows a link. */
    private fun searchRoots(device: UiDevice): String =
        (listOf(STORAGE_ROOT) + removableVolumes(device)).joinToString(" ") { "$it/" }

    /**
     * The mount points of the removable volumes (an SD card, a USB drive), as `/storage/<id>`. The shared storage
     * (`emulated`) and the per-user link (`self`) are not volumes of their own.
     */
    internal fun removableVolumes(device: UiDevice): List<String> =
        device.executeShellCommand("ls $VOLUMES_ROOT").lines().map { it.trim() }
            .filter { it.isNotEmpty() && it !in NOT_VOLUMES }
            .map { "$VOLUMES_ROOT/$it" }

    /** The storage root: the first crumb of the path bar, or, without one, its entry in the list of roots. */
    private fun openSharedStorage(device: UiDevice, picker: String) {
        if (!isOldPicker) {
            click(device, By.res(picker, BREADCRUMB_ID))
            return
        }
        // The first entry that shows a free space is the shared storage: Downloads shows none, a volume comes after.
        openRoot(device, picker) { list ->
            list.children.firstOrNull { it.hasObject(By.res(ROOT_SUMMARY_ID)) }?.findObject(By.res(ROOT_TITLE_ID))
                ?: error("no storage in the list of roots; on screen: ${onScreen(device)}")
        }
    }

    /** A volume comes after the shared storage in the list of roots: take the last. */
    private fun openRemovableVolume(device: UiDevice, picker: String) {
        openRoot(device, picker) { list ->
            val titles = list.findObjects(By.res(ROOT_TITLE_ID))
            check(titles.size > 1) { "no volume besides the shared storage in the picker: ${titles.map { it.text }}" }
            titles.last()
        }
    }

    /**
     * Opens the picker's list of roots (the toolbar's one image button) and takes the one [choose] gives. No entry is
     * read by its label, which is the device's or the volume's own name.
     */
    private fun openRoot(device: UiDevice, picker: String, choose: (UiObject2) -> UiObject2) {
        click(device, By.pkg(picker).clazz(IMAGE_BUTTON))
        retrying(device, "the list of roots") {
            val roots = device.wait(Until.findObject(By.res(picker, ROOTS_LIST_ID)), WAIT_MS)
                ?: error("the picker shows no list of roots; on screen: ${onScreen(device)}")
            choose(roots).click()
        }
    }

    private fun openNewFolderDialog(context: Context, device: UiDevice, picker: String) {
        if (!isOldPicker) {
            click(device, By.res(picker, NEW_FOLDER_ID))
            return
        }
        val resources = context.createPackageContext(picker, 0).resources
        val label = resources.getIdentifier(NEW_FOLDER_LABEL, "string", picker)
        check(label != 0) { "$picker has no text named $NEW_FOLDER_LABEL" }
        device.pressMenu()
        click(device, By.text(resources.getString(label)))
    }

    private fun newGrant(context: Context, before: Set<Uri>): UriPermission? =
        context.contentResolver.persistedUriPermissions
            .firstOrNull { it.isReadPermission && it.isWritePermission && it.uri !in before }

    /**
     * The app that answers the folder picker: Google's on the Google images, AOSP's on the plain ones. Asked of the
     * shell, which sees every package: the app's own package manager hides it on newer Android (package visibility),
     * and a `<queries>` entry would put a test-only declaration in the shipped manifest.
     */
    private fun pickerPackage(device: UiDevice): String =
        device.executeShellCommand("cmd package resolve-activity --brief -a ${Intent.ACTION_OPEN_DOCUMENT_TREE}")
            .lineSequence().map { it.trim() }.firstOrNull { '/' in it }?.substringBefore('/')
            ?: error("no app answers ${Intent.ACTION_OPEN_DOCUMENT_TREE}")

    private fun find(device: UiDevice, selector: BySelector): UiObject2? =
        device.wait(Until.findObject(selector), QUICK_MS)
            ?: device.findObject(By.scrollable(true))?.scrollUntil(Direction.DOWN, Until.findObject(selector))
            ?: device.wait(Until.findObject(selector), WAIT_MS)

    private fun click(device: UiDevice, selector: BySelector) {
        retrying(device, selector.toString()) {
            val node = find(device, selector) ?: error("nothing matched $selector; on screen: ${onScreen(device)}")
            node.click()
        }
    }

    private fun retrying(device: UiDevice, what: String, step: () -> Unit) {
        repeat(STALE_RETRIES) {
            try {
                step()
                return
            } catch (ignored: StaleObjectException) {
                // The screen redrew while looking for the node or before clicking it: look again.
            }
        }
        error("$what went stale $STALE_RETRIES times; on screen: ${onScreen(device)}")
    }

    private fun onScreen(device: UiDevice): List<String> =
        device.findObjects(By.text(Pattern.compile(".+"))).map { it.text }
}
