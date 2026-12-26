package com.example.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.common.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "rsillk_settings")

data class UserSettings(
    val language: AppLanguage = AppLanguage.ARABIC,
    val autoBackgroundSync: Boolean = true,
    val wifiOnlySync: Boolean = false,
    val lastUpdateCheckAt: Long = 0L,
    val lastKnownLatestVersion: String = "",
    val primaryLibraryRepoId: String = "repo-library-primary",
    val appUpdatesRepoId: String = "repo-app-updates"
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_code")
        val AUTO_SYNC = booleanPreferencesKey("auto_background_sync")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only_sync")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check_at")
        val LAST_KNOWN_VERSION = stringPreferencesKey("last_known_latest_version")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            autoBackgroundSync = prefs[Keys.AUTO_SYNC] ?: true,
            wifiOnlySync = prefs[Keys.WIFI_ONLY] ?: false,
            lastUpdateCheckAt = prefs[Keys.LAST_UPDATE_CHECK] ?: 0L,
            lastKnownLatestVersion = prefs[Keys.LAST_KNOWN_VERSION].orEmpty()
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setAutoSync(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SYNC] = enabled }
    }

    suspend fun setWifiOnly(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    suspend fun setLastUpdateCheck(timeMillis: Long, latestVersion: String) {
        context.dataStore.edit {
            it[Keys.LAST_UPDATE_CHECK] = timeMillis
            it[Keys.LAST_KNOWN_VERSION] = latestVersion
        }
    }
}
