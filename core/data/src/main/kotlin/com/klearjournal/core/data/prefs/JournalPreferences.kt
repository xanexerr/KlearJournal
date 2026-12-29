package com.klearjournal.core.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.journalDataStore by preferencesDataStore(name = "journal_preferences")

class JournalPreferences(private val context: Context) {
    private val keyBiometricLock = booleanPreferencesKey("biometric_lock_enabled")
    private val keyDailyReminder = booleanPreferencesKey("daily_reminder_enabled")

    val biometricLockEnabled: Flow<Boolean> = context.journalDataStore.data.map { prefs ->
        prefs[keyBiometricLock] ?: false
    }

    val dailyReminderEnabled: Flow<Boolean> = context.journalDataStore.data.map { prefs ->
        prefs[keyDailyReminder] ?: false
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.journalDataStore.edit { it[keyBiometricLock] = enabled }
    }

    suspend fun setDailyReminderEnabled(enabled: Boolean) {
        context.journalDataStore.edit { it[keyDailyReminder] = enabled }
    }
}
