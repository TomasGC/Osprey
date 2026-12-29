package app.osprey.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import app.osprey.text.Message
import androidx.compose.runtime.setValue
import app.osprey.settings.InputMode
import app.osprey.settings.MediaSettings
import app.osprey.settings.SettingsSession
import app.osprey.settings.SettingsStore
import app.osprey.settings.ThemeChoice
import app.osprey.text.Language
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Locale

/**
 * The Settings screen's state over a [SettingsSession]: every accepted change is saved at once, a
 * refused one saves nothing and sets [message]. [onOutputChosen] opens the output as the library.
 * While [locked] says so, no change is accepted at all (#172). [onChanged] runs after every accepted change, so what
 * was scanned from the old settings can be dropped (#174).
 */
class SettingsState(
    private val store: SettingsStore,
    private val locked: () -> Boolean,
    private val onChanged: () -> Unit,
    private val onOutputChosen: (Path) -> Unit,
    private val systemLanguage: Language = Language.fromSystem(Locale.getDefault()),
) {

    private var session by mutableStateOf(SettingsSession())
    var showing by mutableStateOf(false)

    val settings: MediaSettings get() = session.settings
    val message: Message? get() = session.message

    /** The language of the app: the saved one, or the system's until the first run has saved it. */
    val language: Language get() = settings.language ?: systemLanguage

    /**
     * Loads the saved settings and opens their output as the library. The screen shows when there is
     * no output yet, and once for a library chosen before Settings existed.
     */
    fun start() {
        session = SettingsSession(store.load())
        settings.output?.let { onOutputChosen(Paths.get(it.reference)) }
        showing = !settings.isConfigured || !store.hasSavedSettings()
        if (settings.language == null) setLanguage(systemLanguage)
    }

    /** Leaves the screen, saving what is there so a library from before Settings is not asked about again. */
    fun close() {
        store.save(settings)
        showing = false
    }

    /** Makes [path] the output folder and opens it as the library, unless it overlaps an input. */
    fun chooseOutput(path: Path) {
        if (update(session.withOutput(folderSetting(path)))) onOutputChosen(path)
    }

    fun addInput(path: Path) {
        update(session.addInput(folderSetting(path)))
    }

    fun removeInput(reference: String) {
        update(session.removeInput(reference))
    }

    fun setInputMode(reference: String, mode: InputMode) {
        update(session.withMode(reference, mode))
    }

    /**
     * Fixes the colours, or lets them follow the device. Saved at once, and allowed while [locked]: it touches no
     * folder, so nothing scanned goes stale and [onChanged] has nothing to drop.
     */
    fun setTheme(choice: ThemeChoice) {
        session = session.withTheme(choice)
        store.save(settings)
    }

    /**
     * Sets the language of the app, saved at once. Allowed while [locked]: it touches no folder, so nothing scanned
     * goes stale and [onChanged] has nothing to drop.
     */
    fun setLanguage(choice: Language) {
        session = session.withLanguage(choice)
        store.save(settings)
    }

    /** Keeps [next], saving its settings if they changed. Returns whether they did. Nothing while [locked]. */
    private fun update(next: SettingsSession): Boolean {
        if (locked()) return false
        val changed = next.changedSince(session)
        if (changed) store.save(next.settings)
        session = next
        if (changed) onChanged()
        return changed
    }
}

/** Where "Change" opens the picker: the output folder, while it is there. */
fun SettingsState.outputStart(): Path? = firstExistingFolder(settings.output?.reference)

/** Where "Add folder" opens the picker: the last added input, else the output folder, while they are there. */
fun SettingsState.inputStart(): Path? =
    firstExistingFolder(settings.inputs.lastOrNull()?.folder?.reference, settings.output?.reference)

/** The first of [references] that is a folder now, or null: where a picker should open. */
private fun firstExistingFolder(vararg references: String?): Path? =
    references.filterNotNull().map { Paths.get(it) }.firstOrNull { Files.isDirectory(it) }
