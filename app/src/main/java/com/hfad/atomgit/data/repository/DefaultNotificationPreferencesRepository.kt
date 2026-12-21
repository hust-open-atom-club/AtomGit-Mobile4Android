package com.hfad.atomgit.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.hfad.atomgit.data.alert.AlertMemory
import com.hfad.atomgit.di.ApplicationScope
import com.hfad.atomgit.di.NotificationPreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultNotificationPreferencesRepository @Inject constructor(
    @param:NotificationPreferencesStore private val dataStore: DataStore<Preferences>,
    @param:ApplicationScope private val scope: CoroutineScope,
) : NotificationPreferencesRepository {

    override val enabled: StateFlow<Boolean> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> prefs[KEY_ENABLED] == true }
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = false,
        )

    override suspend fun isEnabled(): Boolean = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> prefs[KEY_ENABLED] == true }
        .first()

    override suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_ENABLED] = enabled
            if (enabled) prefs[KEY_BASELINED] = false
        }
    }

    override suspend fun memory(): AlertMemory {
        val prefs = dataStore.data
            .catch { e ->
                if (e is IOException) emit(emptyPreferences()) else throw e
            }
            .first()
        return AlertMemory(
            baselined = prefs[KEY_BASELINED] == true,
            seenKeys = prefs[KEY_SEEN].orEmpty(),
        )
    }

    override suspend fun saveMemory(memory: AlertMemory) {
        dataStore.edit { prefs ->
            prefs[KEY_BASELINED] = memory.baselined
            prefs[KEY_SEEN] = memory.seenKeys.toSet()
        }
    }

    override suspend fun clearSeen() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_BASELINED)
            prefs.remove(KEY_SEEN)
        }
    }

    override suspend fun selectedProjects(): Set<String> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> prefs[KEY_SELECTED_PROJECTS].orEmpty() }
        .first()

    override suspend fun saveSelectedProjects(keys: Set<String>) {
        dataStore.edit { prefs ->
            prefs[KEY_SELECTED_PROJECTS] = keys
        }
    }

    override suspend fun clearSelectedProjects() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_SELECTED_PROJECTS)
        }
    }

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("alerts_enabled")
        val KEY_BASELINED = booleanPreferencesKey("alerts_baselined")
        val KEY_SEEN = stringSetPreferencesKey("alerts_seen")
        val KEY_SELECTED_PROJECTS = stringSetPreferencesKey("notification_selected_projects")
    }
}
