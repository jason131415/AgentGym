package com.jason.agentgym.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.jason.agentgym.domain.model.LearningPathMode
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * AG-BEG-03: which learning-path ordering the user follows
 * ([LearningPathMode.RECOMMENDED] or [LearningPathMode.FULL]).
 *
 * Same persistence rules as the theme preference: ViewModels depend on this
 * repository, never on DataStore directly. Reading progress and answer history
 * are path-independent — only the ordering mode is stored here.
 */
@Singleton
class LearningPathPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    /** Emits the selected path mode; defaults to the recommended path. */
    val pathMode: Flow<LearningPathMode> = dataStore.data.map { preferences ->
        LearningPathMode.fromStorage(preferences[KEY_PATH_MODE])
    }

    suspend fun setPathMode(mode: LearningPathMode) {
        dataStore.edit { preferences ->
            preferences[KEY_PATH_MODE] = mode.name
        }
    }

    private companion object {
        val KEY_PATH_MODE = stringPreferencesKey("learning_path_mode")
    }
}
