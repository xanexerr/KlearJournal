package com.klearjournal.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.klearjournal.core.data.repository.JournalRepository
import com.klearjournal.core.model.JournalMood
import com.klearjournal.core.model.JournalStats
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val biometricLockEnabled: Boolean = false,
    val dailyReminderEnabled: Boolean = false,
    val stats: JournalStats = JournalStats(0, 0, 0, 0),
    val countsByEpochDay: Map<Long, Int> = emptyMap(),
    val moodCounts: Map<JournalMood, Int> = emptyMap(),
    val isBusy: Boolean = false,
)

class SettingsViewModel(
    private val repository: JournalRepository,
) : ViewModel() {

    private val isBusy = MutableStateFlow(false)
    private val _messages = MutableSharedFlow<String>()
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.biometricLockEnabled,
        repository.dailyReminderEnabled,
        repository.observeStats(),
        repository.observeAllEntries(),
        isBusy,
    ) { lockEnabled, reminderEnabled, stats, entries, busy ->
        val dayCounts = entries.groupingBy { it.entryDateEpochDay }.eachCount()
        val moodMap = entries.mapNotNull { it.mood }.groupingBy { it }.eachCount()
        SettingsUiState(
            biometricLockEnabled = lockEnabled,
            dailyReminderEnabled = reminderEnabled,
            stats = stats,
            countsByEpochDay = dayCounts,
            moodCounts = moodMap,
            isBusy = busy,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch { repository.setBiometricLockEnabled(enabled) }
    }

    fun setDailyReminder(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDailyReminderEnabled(enabled)
            _messages.emit(
                if (enabled) "Daily reminder scheduled for 21:00" else "Daily reminder turned off",
            )
        }
    }

    fun exportMarkdownZip(outputUri: Uri) {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            try {
                val count = repository.exportMarkdownZip(outputUri)
                _messages.emit("Exported $count entries as Markdown ZIP")
            } catch (t: Throwable) {
                _messages.emit("Export failed: ${t.message}")
            } finally {
                isBusy.value = false
            }
        }
    }

    fun exportEncryptedBackup(outputUri: Uri, passphrase: String) {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            try {
                val count = repository.exportEncryptedBackup(outputUri, passphrase)
                _messages.emit("Encrypted backup saved ($count entries)")
            } catch (t: Throwable) {
                _messages.emit("Backup failed: ${t.message}")
            } finally {
                isBusy.value = false
            }
        }
    }

    fun restoreEncryptedBackup(inputUri: Uri, passphrase: String) {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            try {
                val count = repository.restoreEncryptedBackup(inputUri, passphrase)
                _messages.emit("Restored $count entries successfully")
            } catch (t: Throwable) {
                _messages.emit("Restore failed: ${t.message}")
            } finally {
                isBusy.value = false
            }
        }
    }

    companion object {
        fun factory(repository: JournalRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    SettingsViewModel(repository) as T
            }
    }
}
