package com.monmmdic.app.data

/** The user's choice of colors. */
enum class ThemeMode {
    LIGHT,
    DARK,

    /** Follows the phone's setting; the default until the user picks a theme. */
    SYSTEM;

    fun isDark(isSystemDark: Boolean): Boolean = when (this) {
        LIGHT -> false
        DARK -> true
        SYSTEM -> isSystemDark
    }

    /** The opposite of the colors currently shown, as an explicit choice. */
    fun toggled(isSystemDark: Boolean): ThemeMode = if (isDark(isSystemDark)) LIGHT else DARK

    companion object {
        /** Reads a persisted [name]; a missing or unknown value gives [SYSTEM]. */
        fun fromSavedName(name: String?): ThemeMode =
            entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}
