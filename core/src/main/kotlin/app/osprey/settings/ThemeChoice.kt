package app.osprey.settings

/** Which colours the apps wear: the device's own light or dark setting, or one the user fixed in Settings. */
enum class ThemeChoice(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    ;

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
