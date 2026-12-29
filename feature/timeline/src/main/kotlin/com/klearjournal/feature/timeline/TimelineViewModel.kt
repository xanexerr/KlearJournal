package com.klearjournal.feature.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.klearjournal.core.data.repository.JournalRepository
import com.klearjournal.core.model.JournalEntry
import com.klearjournal.core.model.JournalMood
import com.klearjournal.core.model.JournalTag
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class TimelineUiState(
    val searchQuery: String = "",
    val selectedMood: JournalMood? = null,
    val selectedTagId: Long? = null,
    val entries: List<JournalEntry> = emptyList(),
    val onThisDayEntries: List<JournalEntry> = emptyList(),
    val allTags: List<JournalTag> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class TimelineViewModel(
    private val repository: JournalRepository,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedMood = MutableStateFlow<JournalMood?>(null)
    private val selectedTagId = MutableStateFlow<Long?>(null)

    private val searchedFlow = searchQuery.flatMapLatest { q ->
        if (q.isBlank()) repository.observeAllEntries() else repository.searchEntries(q)
    }

    val uiState: StateFlow<TimelineUiState> = combine(
        searchQuery,
        selectedMood,
        selectedTagId,
        searchedFlow,
        repository.observeAllEntries(),
        repository.observeAllTags(),
    ) { values ->
        val query = values[0] as String
        val mood = values[1] as JournalMood?
        val tagId = values[2] as Long?
        @Suppress("UNCHECKED_CAST")
        val rawEntries = values[3] as List<JournalEntry>
        @Suppress("UNCHECKED_CAST")
        val allEntries = values[4] as List<JournalEntry>
        @Suppress("UNCHECKED_CAST")
        val tags = values[5] as List<JournalTag>

        val filtered = rawEntries.filter { entry ->
            (mood == null || entry.mood == mood) &&
                (tagId == null || entry.tags.any { it.tagId == tagId })
        }

        val today = LocalDate.now()
        val onThisDay = allEntries.filter { entry ->
            val d = LocalDate.ofEpochDay(entry.entryDateEpochDay)
            d.month == today.month && d.dayOfMonth == today.dayOfMonth && d.year < today.year
        }

        TimelineUiState(
            searchQuery = query,
            selectedMood = mood,
            selectedTagId = tagId,
            entries = filtered,
            onThisDayEntries = onThisDay,
            allTags = tags,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TimelineUiState(),
    )

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun toggleMoodFilter(mood: JournalMood) {
        selectedMood.value = if (selectedMood.value == mood) null else mood
    }

    fun toggleTagFilter(tagId: Long) {
        selectedTagId.value = if (selectedTagId.value == tagId) null else tagId
    }

    companion object {
        fun factory(repository: JournalRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    TimelineViewModel(repository) as T
            }
    }
}
