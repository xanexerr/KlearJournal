package com.klearjournal.core.model

enum class JournalMood(
    val code: String,
    val label: String,
    val emoji: String,
    val colorHex: Long,
) {
    HAPPY("HAPPY", "Happy", "😊", 0xFFF59E0B),
    GRATEFUL("GRATEFUL", "Grateful", "🙏", 0xFF10B981),
    CALM("CALM", "Calm", "😌", 0xFF3B82F6),
    EXCITED("EXCITED", "Excited", "🤩", 0xFFEC4899),
    TIRED("TIRED", "Tired", "😴", 0xFF6366F1),
    STRESSED("STRESSED", "Stressed", "😣", 0xFFEF4444),
    SAD("SAD", "Sad", "😔", 0xFF64748B),
    ;

    companion object {
        fun fromCode(code: String?): JournalMood? = entries.firstOrNull { it.code == code }
    }
}

data class JournalAttachment(
    val attachmentId: Long,
    val entryId: Long,
    val filePath: String,
    val sha256: String,
    val width: Int,
    val height: Int,
    val sortOrder: Int,
)

data class JournalTag(
    val tagId: Long,
    val name: String,
    val entryCount: Int = 0,
)

data class JournalEntry(
    val entryId: Long,
    val title: String,
    val body: String,
    val mood: JournalMood?,
    val entryDateEpochDay: Long,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val isPinned: Boolean,
    val locationLabel: String?,
    val attachments: List<JournalAttachment> = emptyList(),
    val tags: List<JournalTag> = emptyList(),
)

data class JournalStats(
    val totalEntries: Int,
    val currentStreakDays: Int,
    val totalPhotos: Int,
    val totalWords: Int,
)
