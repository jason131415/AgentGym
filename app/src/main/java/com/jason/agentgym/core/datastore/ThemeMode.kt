package com.jason.agentgym.core.datastore

/**
 * Persisted theme preference.
 *
 * P1-01 DataStore stores exactly this one setting (see ThemePreferencesRepository).
 */
enum class ThemeMode(val storageValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.storageValue == value } ?: SYSTEM
    }
}
