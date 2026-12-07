package com.ffanalyzer.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ff_analyzer_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val DARK_THEME_ENABLED = booleanPreferencesKey("dark_theme_enabled")
        val OVERLAY_ENABLED = booleanPreferencesKey("overlay_enabled")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val OVERLAY_SCALE = floatPreferencesKey("overlay_scale")
        val AUTO_SAVE_SESSIONS = booleanPreferencesKey("auto_save_sessions")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val DEFAULT_EXPORT_FORMAT = stringPreferencesKey("default_export_format")
        val SELECTED_PACKAGE_NAME = stringPreferencesKey("selected_package_name")
        val SELECTED_APP_NAME = stringPreferencesKey("selected_app_name")
    }

    val settingsFlow: Flow<AnalyzerSettings> = context.dataStore.data.map { prefs ->
        AnalyzerSettings(
            darkThemeEnabled = prefs[Keys.DARK_THEME_ENABLED] ?: false,
            overlayEnabled = prefs[Keys.OVERLAY_ENABLED] ?: true,
            overlayOpacity = prefs[Keys.OVERLAY_OPACITY] ?: 0.88f,
            overlayScale = prefs[Keys.OVERLAY_SCALE] ?: 1.0f,
            autoSaveSessions = prefs[Keys.AUTO_SAVE_SESSIONS] ?: true,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            defaultExportFormat = prefs[Keys.DEFAULT_EXPORT_FORMAT] ?: "JSON"
        )
    }

    val selectedPackageFlow: Flow<Pair<String, String>> = context.dataStore.data.map { prefs ->
        Pair(
            prefs[Keys.SELECTED_PACKAGE_NAME] ?: "",
            prefs[Keys.SELECTED_APP_NAME] ?: ""
        )
    }

    suspend fun setSelectedApp(packageName: String, appName: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SELECTED_PACKAGE_NAME] = packageName
            prefs[Keys.SELECTED_APP_NAME] = appName
        }
    }

    suspend fun updateDarkThemeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME_ENABLED] = enabled }
    }

    suspend fun updateOverlayEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.OVERLAY_ENABLED] = enabled }
    }

    suspend fun updateOverlayOpacity(opacity: Float) {
        context.dataStore.edit { it[Keys.OVERLAY_OPACITY] = opacity.coerceIn(0.35f, 1.0f) }
    }

    suspend fun updateOverlayScale(scale: Float) {
        context.dataStore.edit { it[Keys.OVERLAY_SCALE] = scale.coerceIn(0.75f, 1.35f) }
    }

    suspend fun updateAutoSave(autoSave: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SAVE_SESSIONS] = autoSave }
    }

    suspend fun updateNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun updateDefaultExportFormat(format: String) {
        context.dataStore.edit { it[Keys.DEFAULT_EXPORT_FORMAT] = format }
    }
}
