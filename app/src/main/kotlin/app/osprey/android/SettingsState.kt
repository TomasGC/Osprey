package app.osprey.android

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import app.osprey.text.Message
import androidx.compose.runtime.setValue
import app.osprey.settings.FolderSetting
import app.osprey.settings.InputMode
import app.osprey.settings.MediaSettings
import app.osprey.settings.SettingsSession
import app.osprey.settings.SettingsStore
import app.osprey.settings.ThemeChoice
import app.osprey.text.Language
import java.util.Locale

/**
 * The Settings screen's state over a [SettingsSession]: every accepted change is saved at once, a
 * refused one saves nothing and sets [message]. [onOutputChosen] opens the output as the library.
 * A folder grant that no setting refers to any more is handed to [releaseGrant], so refused picks
 * and removed folders never pile up against the system's limit on persisted grants. While [locked]
 * says so, no change is accepted at all (#172). [onChanged] runs after every accepted change, so what was scanned
 * from the old settings can be dropped (#174).
 */
class SettingsState(
    private val store: SettingsStore,
    private val locked: () -> Boolean,
    private val onChanged: () -> Unit,
    private val onOutputChosen: (FolderSetting) -> Unit,
    private val releaseGrant: (String) -> Unit,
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
    /**
     * Takes only the saved theme, before the first frame: [start] runs once the screen is up, too late to paint the
     * first frame, the window and the system bars in the colours the user chose.
     */
    fun preloadTheme() {
        session = session.withTheme(store.load().theme)
    }

    fun start() {
        session = SettingsSession(store.load())
        settings.output?.let(onOutputChosen)
        showing = !settings.isConfigured || !store.hasSavedSettings()
        if (settings.language == null) setLanguage(systemLanguage)
    }

    /** Leaves the screen, saving what is there so a library from before Settings is not asked about again. */
    fun close() {
        store.save(settings)
        showing = false
    }

    /** Makes [folder] the output and opens it as the library, unless it overlaps an input. */
    fun chooseOutput(folder: FolderSetting) {
        val previous = settings.output?.reference
        if (update(session.withOutput(folder))) onOutputChosen(folder)
        releaseUnusedGrants(settings, releaseGrant, previous, folder.reference)
    }

    fun addInput(folder: FolderSetting) {
        update(session.addInput(folder))
        releaseUnusedGrants(settings, releaseGrant, folder.reference)
    }

    fun removeInput(reference: String) {
        update(session.removeInput(reference))
        releaseUnusedGrants(settings, releaseGrant, reference)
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

/** Hands every one of [references] that [settings] no longer use to [releaseGrant]. */
private fun releaseUnusedGrants(settings: MediaSettings, releaseGrant: (String) -> Unit, vararg references: String?) {
    for (reference in references.filterNotNull().distinct()) {
        if (!settings.uses(reference)) releaseGrant(reference)
    }
}

/** Whether [reference] is the output folder or one of the input folders. */
private fun MediaSettings.uses(reference: String): Boolean =
    output?.reference == reference || inputs.any { it.folder.reference == reference }
