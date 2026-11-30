package com.example.util

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

private val Context.themeDataStore by preferencesDataStore(name = "shopledger_theme_prefs")

object ThemePreferenceStore {
    private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")

    fun observeThemeMode(context: Context): Flow<ThemeMode> {
        return context.applicationContext.themeDataStore.data.map { prefs ->
            val raw = prefs[KEY_THEME_MODE]
            enumValues<ThemeMode>().firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
        }
    }

    suspend fun setThemeMode(context: Context, mode: ThemeMode) {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.name
        }
    }
}
