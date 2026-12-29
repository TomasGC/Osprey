package app.osprey.settings

import app.osprey.text.Message

enum class SettingsRejection {
    INPUT_INSIDE_OUTPUT,
    INPUT_CONTAINS_OUTPUT,
    INPUT_OVERLAPS_INPUT,
    OUTPUT_OVERLAPS_INPUT,
}

/** The outcome of changing [MediaSettings]: the new settings, or why the change was refused. */
sealed interface SettingsResult {
    data class Accepted(val settings: MediaSettings) : SettingsResult

    /**
     * @property candidate The folder the user tried to set or add.
     * @property conflictsWith The folder already in the settings that it collides with.
     */
    data class Rejected(
        val reason: SettingsRejection,
        val candidate: FolderSetting,
        val conflictsWith: FolderSetting,
    ) : SettingsResult {

        /** A sentence for the user, naming both folders. */
        val message: Message
            get() {
                val key = when (reason) {
                    SettingsRejection.INPUT_INSIDE_OUTPUT -> "settings.rejected.insideOutput"
                    SettingsRejection.INPUT_CONTAINS_OUTPUT -> "settings.rejected.containsOutput"
                    SettingsRejection.INPUT_OVERLAPS_INPUT -> "settings.rejected.overlapsInput"
                    SettingsRejection.OUTPUT_OVERLAPS_INPUT -> "settings.rejected.outputOverlapsInput"
                }
                return Message.of(key, candidate.displayName, conflictsWith.displayName)
            }
    }
}
