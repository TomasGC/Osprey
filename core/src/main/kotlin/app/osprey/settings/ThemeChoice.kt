package app.osprey.settings

import app.osprey.text.Message

/** Which colours the apps wear: the device's own light or dark setting, or one the user fixed in Settings. */
enum class ThemeChoice {
    SYSTEM,
    LIGHT,
    DARK,
    ;

    /** The name of this choice in Settings, in the language chosen. */
    val title: Message get() = Message.of("theme.${name.lowercase()}")

    /** True when this choice paints the dark colours, given whether the device is set to dark. */
    fun isDark(systemIsDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemIsDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        /** The choice saved under [name]; anything unknown, or nothing, follows the system. */
        fun fromName(name: String?): ThemeChoice = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}
