package com.example.util

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class AppSessionPrefs(
    val rememberMe: Boolean = false,
    val savedIdentifier: String = "",
    val savedRoleType: String = "",
    val savedWorkerId: String = "",
    val isUnlocked: Boolean = false,
    val autoLogoutMinutes: Int = 5,
    val lockOnScreenOff: Boolean = true,
    val lastActivityMillis: Long = 0L
)

private val Context.sessionDataStore by preferencesDataStore(name = "shopledger_session_prefs")

object SessionPreferenceStore {
    const val ROLE_ADMIN = "ADMIN"
    const val ROLE_WORKER = "WORKER"

    const val DEFAULT_AUTO_LOGOUT_MINUTES = 5
    val AUTO_LOGOUT_OPTIONS_MINUTES = listOf(1, 2, 5, 10, 30, 60, 120, 1440, 0)

    private val KEY_REMEMBER_ME = booleanPreferencesKey("remember_me")
    private val KEY_SAVED_IDENTIFIER = stringPreferencesKey("saved_identifier")
    private val KEY_SAVED_ROLE = stringPreferencesKey("saved_role")
    private val KEY_SAVED_WORKER_ID = stringPreferencesKey("saved_worker_id")
    private val KEY_IS_UNLOCKED = booleanPreferencesKey("is_unlocked")
    private val KEY_AUTO_LOGOUT_MIN = intPreferencesKey("auto_logout_minutes")
    private val KEY_LOCK_ON_SCREEN_OFF = booleanPreferencesKey("lock_on_screen_off")
    private val KEY_LAST_ACTIVITY_MS = longPreferencesKey("last_activity_ms")

    fun observePrefs(context: Context): Flow<AppSessionPrefs> {
        return context.applicationContext.sessionDataStore.data.map { prefs ->
            AppSessionPrefs(
                rememberMe = prefs[KEY_REMEMBER_ME] ?: false,
                savedIdentifier = prefs[KEY_SAVED_IDENTIFIER] ?: "",
                savedRoleType = prefs[KEY_SAVED_ROLE] ?: "",
                savedWorkerId = prefs[KEY_SAVED_WORKER_ID] ?: "",
                isUnlocked = prefs[KEY_IS_UNLOCKED] ?: false,
                autoLogoutMinutes = prefs[KEY_AUTO_LOGOUT_MIN] ?: DEFAULT_AUTO_LOGOUT_MINUTES,
                lockOnScreenOff = prefs[KEY_LOCK_ON_SCREEN_OFF] ?: true,
                lastActivityMillis = prefs[KEY_LAST_ACTIVITY_MS] ?: 0L
            )
        }
    }

    suspend fun getPrefs(context: Context): AppSessionPrefs {
        return observePrefs(context).first()
    }

    suspend fun saveUnlockedSession(
        context: Context,
        rememberMe: Boolean,
        identifier: String,
        roleType: String,
        workerId: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ) {
        context.applicationContext.sessionDataStore.edit { prefs ->
            prefs[KEY_REMEMBER_ME] = rememberMe
            prefs[KEY_SAVED_IDENTIFIER] = if (rememberMe) identifier.trim() else ""
            prefs[KEY_SAVED_ROLE] = if (rememberMe) roleType else ""
            prefs[KEY_SAVED_WORKER_ID] = if (rememberMe) workerId else ""
            prefs[KEY_IS_UNLOCKED] = rememberMe
            prefs[KEY_LAST_ACTIVITY_MS] = nowMillis
        }
    }

    suspend fun setAutoLogoutMinutes(
        context: Context,
        minutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val safeMinutes = minutes.coerceAtLeast(0)
        context.applicationContext.sessionDataStore.edit { prefs ->
            prefs[KEY_AUTO_LOGOUT_MIN] = safeMinutes
            prefs[KEY_LAST_ACTIVITY_MS] = nowMillis
        }
    }

    suspend fun setLockOnScreenOff(
        context: Context,
        enabled: Boolean
    ) {
        context.applicationContext.sessionDataStore.edit { prefs ->
            prefs[KEY_LOCK_ON_SCREEN_OFF] = enabled
        }
    }

    suspend fun updateActivityTimestamp(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        context.applicationContext.sessionDataStore.edit { prefs ->
            prefs[KEY_LAST_ACTIVITY_MS] = nowMillis
        }
    }

    suspend fun lockSession(context: Context, clearRemembered: Boolean = false) {
        context.applicationContext.sessionDataStore.edit { prefs ->
            prefs[KEY_IS_UNLOCKED] = false
            if (clearRemembered) {
                prefs[KEY_REMEMBER_ME] = false
                prefs[KEY_SAVED_IDENTIFIER] = ""
                prefs[KEY_SAVED_ROLE] = ""
                prefs[KEY_SAVED_WORKER_ID] = ""
            }
        }
    }

    fun isSessionExpired(
        autoLogoutMinutes: Int,
        lastActivityMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (autoLogoutMinutes <= 0) return false
        if (lastActivityMillis <= 0L) return false
        val timeoutMillis = autoLogoutMinutes * 60_000L
        return (nowMillis - lastActivityMillis) >= timeoutMillis
    }

    fun shouldAutoUnlockOnLaunch(
        prefs: AppSessionPrefs,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!prefs.rememberMe || !prefs.isUnlocked) return false
        if (prefs.savedRoleType.isBlank()) return false
        return !isSessionExpired(prefs.autoLogoutMinutes, prefs.lastActivityMillis, nowMillis)
    }

    fun formatAutoLogoutOption(minutes: Int, isAmharic: Boolean): String {
        return when (minutes) {
            0 -> if (isAmharic) "ጠፍቷል (Off)" else "Off (Manual)"
            1 -> if (isAmharic) "1 ደቂቃ" else "1 Min"
            2 -> if (isAmharic) "2 ደቂቃ" else "2 Min"
            5 -> if (isAmharic) "5 ደቂቃ (ነባሪ)" else "5 Min (Default)"
            10 -> if (isAmharic) "10 ደቂቃ" else "10 Min"
            30 -> if (isAmharic) "30 ደቂቃ" else "30 Min"
            60 -> if (isAmharic) "1 ሰዓት (በየሰዓቱ)" else "1 Hr (Hourly)"
            120 -> if (isAmharic) "2 ሰዓት" else "2 Hr"
            1440 -> if (isAmharic) "24 ሰዓት (በቀን አንድ ጊዜ)" else "24 Hr (Daily)"
            else -> if (isAmharic) "$minutes ደቂቃ" else "$minutes Min"
        }
    }
}
