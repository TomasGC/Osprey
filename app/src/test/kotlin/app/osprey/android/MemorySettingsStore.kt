package app.osprey.android

import app.osprey.settings.MediaSettings
import app.osprey.settings.SettingsStore

/** Settings kept in memory: what was saved last is what loads. */
class MemorySettingsStore : SettingsStore {
    var stored = MediaSettings()

    override fun load() = stored

    override fun save(settings: MediaSettings) {
        stored = settings
    }

    override fun hasSavedSettings() = false
}
