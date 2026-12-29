package com.klearjournal.feature.editor

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.klearjournal.core.data.media.StoredMediaPhoto
import com.klearjournal.core.data.repository.JournalRepository
import com.klearjournal.core.model.JournalMood
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class EditorUiState(
    val entryId: Long? = null,
    val title: String = "",
    val body: String = "",
    val mood: JournalMood? = null,
    val entryDateEpochDay: Long = LocalDate.now().toEpochDay(),
    val isPinned: Boolean = false,
    val attachments: List<StoredMediaPhoto> = emptyList(),
    val tags: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
)

class EditorViewModel(
    private val repository: JournalRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    fun loadOrStart(
        entryId: Long?,
        initialEpochDay: Long,
        initialSharedUris: List<Uri> = emptyList(),
        initialPrompt: String? = null,
    ) {
        viewModelScope.launch {
            _uiState.value = EditorUiState(
                entryId = entryId,
                entryDateEpochDay = initialEpochDay,
                isLoading = true,
            )

            if (entryId != null && entryId > 0L) {
                val existing = repository.getEntryById(entryId)
                if (existing != null) {
                    _uiState.value = EditorUiState(
                        entryId = existing.entryId,
                        title = existing.title,
                        body = existing.body,
                        mood = existing.mood,
                        entryDateEpochDay = existing.entryDateEpochDay,
                        isPinned = existing.isPinned,
                        attachments = existing.attachments.map {
                            StoredMediaPhoto(it.filePath, it.sha256, it.width, it.height)
                        },
                        tags = existing.tags.map { it.name },
                        isLoading = false,
                    )
                    return@launch
                }
            }

            val imported = if (initialSharedUris.isNotEmpty()) {
                repository.importPhotos(initialSharedUris)
            } else {
                emptyList()
            }

            _uiState.value = EditorUiState(
                entryId = null,
                title = initialPrompt?.takeIf { it.isNotBlank() } ?: "",
                entryDateEpochDay = initialEpochDay,
                attachments = imported,
                isLoading = false,
            )
        }
    }

    fun toggleChecklistLineAndPersist(lineIndex: Int) {
        val state = _uiState.value
        val lines = state.body.lines().toMutableList()
        if (lineIndex !in lines.indices) return
        val line = lines[lineIndex]
        val indent = line.takeWhile { it == ' ' || it == '\t' }
        val trimmed = line.drop(indent.length)
        lines[lineIndex] = when {
            trimmed.startsWith("- [ ] ") -> "$indent- [x] ${trimmed.drop(6)}"
            trimmed.startsWith("- [x] ", ignoreCase = true) -> "$indent- [ ] ${trimmed.drop(6)}"
            else -> return
        }
        val updatedBody = lines.joinToString("\n")
        _uiState.update { it.copy(body = updatedBody) }
        val id = state.entryId ?: return
        viewModelScope.launch {
            repository.updateEntryBody(id, updatedBody)
        }
    }

    fun onTitleChange(title: String) = _uiState.update { it.copy(title = title) }
    fun onBodyChange(body: String) = _uiState.update { it.copy(body = body) }
    fun onMoodSelect(mood: JournalMood) = _uiState.update {
        it.copy(mood = if (it.mood == mood) null else mood)
    }
    fun onDateChange(epochDay: Long) = _uiState.update { it.copy(entryDateEpochDay = epochDay) }
    fun onTogglePin() = _uiState.update { it.copy(isPinned = !it.isPinned) }

    fun appendMarkdownSnippet(snippet: String) {
        _uiState.update { state ->
            val prefix = if (state.body.isEmpty() || state.body.endsWith("\n")) "" else "\n"
            state.copy(body = state.body + prefix + snippet)
        }
    }

    fun addTag(rawTag: String) {
        val clean = rawTag.trim().removePrefix("#").trim()
        if (clean.isEmpty()) return
        _uiState.update { state ->
            if (state.tags.any { it.equals(clean, ignoreCase = true) }) state
            else state.copy(tags = state.tags + clean)
        }
    }

    fun removeTag(tag: String) {
        _uiState.update { it.copy(tags = it.tags - tag) }
    }

    fun addPhotoUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val imported = repository.importPhotos(uris)
            _uiState.update { state ->
                val existingHashes = state.attachments.map { it.sha256 }.toSet()
                val fresh = imported.filter { it.sha256 !in existingHashes }
                state.copy(attachments = state.attachments + fresh)
            }
        }
    }

    fun removeAttachment(photo: StoredMediaPhoto) {
        _uiState.update { it.copy(attachments = it.attachments - photo) }
    }

    fun save(onDone: () -> Unit) {
        val s = _uiState.value
        if (s.isSaving) return
        if (s.title.isBlank() && s.body.isBlank() && s.attachments.isEmpty()) {
            onDone()
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                repository.saveEntry(
                    entryId = s.entryId,
                    title = s.title,
                    body = s.body,
                    mood = s.mood,
                    entryDateEpochDay = s.entryDateEpochDay,
                    isPinned = s.isPinned,
                    locationLabel = null,
                    attachments = s.attachments,
                    tagNames = s.tags,
                )
                _uiState.update { it.copy(isSaving = false, isSaved = true) }
                onDone()
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = _uiState.value.entryId ?: run {
            onDone()
            return
        }
        viewModelScope.launch {
            repository.deleteEntry(id)
            onDone()
        }
    }

    companion object {
        fun factory(repository: JournalRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    EditorViewModel(repository) as T
            }
    }
}
