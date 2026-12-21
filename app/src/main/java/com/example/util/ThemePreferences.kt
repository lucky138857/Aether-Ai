package com.example.util

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aetherPrefs by preferencesDataStore(name = "aether_preferences")

class ThemePreferences(private val context: Context) {
    private val darkModeKey = booleanPreferencesKey("dark_mode_enabled")

    val isDarkMode: Flow<Boolean> = context.aetherPrefs.data.map { prefs ->
        prefs[darkModeKey] ?: true
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.aetherPrefs.edit { prefs ->
            prefs[darkModeKey] = enabled
        }
    }
}
