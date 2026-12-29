package com.klearjournal.core.data.repository

import android.content.Context
import android.net.Uri
import com.klearjournal.core.data.backup.JournalBackupManager
import com.klearjournal.core.data.local.EntryTagCrossRef
import com.klearjournal.core.data.local.JournalAttachmentEntity
import com.klearjournal.core.data.local.JournalDao
import com.klearjournal.core.data.local.JournalEntryEntity
import com.klearjournal.core.data.local.JournalTagEntity
import com.klearjournal.core.data.local.toDomain
import com.klearjournal.core.data.media.PrivateMediaStore
import com.klearjournal.core.data.media.StoredMediaPhoto
import com.klearjournal.core.data.prefs.JournalPreferences
import com.klearjournal.core.data.reminder.DailyReminderScheduler
import com.klearjournal.core.model.JournalEntry
import com.klearjournal.core.model.JournalMood
import com.klearjournal.core.model.JournalStats
import com.klearjournal.core.model.JournalTag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class JournalRepository(
    private val context: Context,
    private val journalDao: JournalDao,
    private val mediaStore: PrivateMediaStore,
    private val preferences: JournalPreferences,
    private val backupManager: JournalBackupManager,
) {
    val biometricLockEnabled: Flow<Boolean> = preferences.biometricLockEnabled
    val dailyReminderEnabled: Flow<Boolean> = preferences.dailyReminderEnabled

    fun observeAllEntries(): Flow<List<JournalEntry>> =
        journalDao.observeAllEntries().map { list -> list.map { it.toDomain() } }

    fun observeEntriesByDay(epochDay: Long): Flow<List<JournalEntry>> =
        journalDao.observeEntriesByDay(epochDay).map { list -> list.map { it.toDomain() } }

    fun searchEntries(query: String): Flow<List<JournalEntry>> {
        val trimmed = query.trim()
        val cleanTag = trimmed.removePrefix("#")
        val sanitizedFts = trimmed
            .replace("\"", "")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .joinToString(" ") { "\"$it\"*" }
            .ifBlank { "\"\"" }
        return journalDao.searchEntries(
            ftsQuery = sanitizedFts,
            rawQuery = trimmed,
            cleanTagQuery = cleanTag,
        ).map { list -> list.map { it.toDomain() } }
    }

    fun observeAllTags(): Flow<List<JournalTag>> =
        journalDao.observeAllTagsWithCounts().map { rows ->
            rows.map { JournalTag(tagId = it.tagId, name = it.name, entryCount = it.entryCount) }
        }

    fun observeStats(): Flow<JournalStats> = observeAllEntries().map { entries ->
        val days = entries.map { it.entryDateEpochDay }.toSet()
        var streak = 0
        var cursor = LocalDate.now().toEpochDay()
        if (cursor !in days && (cursor - 1) in days) {
            cursor -= 1
        }
        while (cursor in days) {
            streak++
            cursor--
        }
        val words = entries.sumOf { entry ->
            (entry.title + " " + entry.body).trim().split(Regex("\\s+")).count { it.isNotBlank() }
        }
        JournalStats(
            totalEntries = entries.size,
            currentStreakDays = streak,
            totalPhotos = entries.sumOf { it.attachments.size },
            totalWords = words,
        )
    }

    suspend fun getEntryById(entryId: Long): JournalEntry? =
        journalDao.getEntryById(entryId)?.toDomain()

    suspend fun importPhotos(uris: List<Uri>): List<StoredMediaPhoto> =
        uris.mapNotNull { mediaStore.importFromUri(it) }

    suspend fun saveEntry(
        entryId: Long?,
        title: String,
        body: String,
        mood: JournalMood?,
        entryDateEpochDay: Long,
        isPinned: Boolean,
        locationLabel: String?,
        attachments: List<StoredMediaPhoto>,
        tagNames: List<String>,
    ): Long {
        val now = System.currentTimeMillis()
        val existing = entryId?.let { journalDao.getEntryById(it) }
        val savedId = journalDao.upsertEntry(
            JournalEntryEntity(
                entryId = existing?.entry?.entryId ?: 0L,
                title = title.trim(),
                body = body.trimEnd(),
                mood = mood?.code,
                entryDateEpochDay = entryDateEpochDay,
                createdAtMs = existing?.entry?.createdAtMs ?: now,
                updatedAtMs = now,
                isPinned = isPinned,
                locationLabel = locationLabel?.trim()?.takeIf { it.isNotEmpty() },
            ),
        )

        val oldPaths = existing?.attachments?.map { it.filePath }?.toSet().orEmpty()
        journalDao.clearAttachmentsForEntry(savedId)
        if (attachments.isNotEmpty()) {
            journalDao.insertAttachments(
                attachments.mapIndexed { idx, photo ->
                    JournalAttachmentEntity(
                        entryId = savedId,
                        filePath = photo.filePath,
                        sha256 = photo.sha256,
                        width = photo.width,
                        height = photo.height,
                        sortOrder = idx,
                    )
                },
            )
        }
        val newPaths = attachments.map { it.filePath }.toSet()
        for (removed in oldPaths - newPaths) {
            if (journalDao.countReferencesToFile(removed) == 0) {
                mediaStore.deleteIfExists(removed)
            }
        }

        journalDao.clearTagsForEntry(savedId)
        val tagRefs = mutableListOf<EntryTagCrossRef>()
        for (rawTag in tagNames.map { it.trim().removePrefix("#").trim() }.filter { it.isNotEmpty() }.distinct()) {
            val existingTag = journalDao.findTagByName(rawTag)
            val tagId = existingTag?.tagId ?: journalDao.insertTag(JournalTagEntity(name = rawTag))
            tagRefs.add(EntryTagCrossRef(entryId = savedId, tagId = tagId))
        }
        if (tagRefs.isNotEmpty()) {
            journalDao.insertEntryTags(tagRefs)
        }
        return savedId
    }

    suspend fun togglePin(entryId: Long) {
        journalDao.togglePin(entryId)
    }

    suspend fun deleteEntry(entryId: Long) {
        val existing = journalDao.getEntryById(entryId)
        journalDao.deleteEntry(entryId)
        existing?.attachments?.forEach { att ->
            if (journalDao.countReferencesToFile(att.filePath) == 0) {
                mediaStore.deleteIfExists(att.filePath)
            }
        }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        preferences.setBiometricLockEnabled(enabled)
    }

    suspend fun setDailyReminderEnabled(enabled: Boolean) {
        preferences.setDailyReminderEnabled(enabled)
        DailyReminderScheduler.setEnabled(context, enabled)
    }

    suspend fun updateEntryBody(entryId: Long, newBody: String) {
        val existing = journalDao.getEntryById(entryId) ?: return
        journalDao.upsertEntry(
            existing.entry.copy(
                body = newBody,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun exportMarkdownZip(outputUri: Uri): Int =
        backupManager.exportMarkdownZip(outputUri)

    suspend fun exportEncryptedBackup(outputUri: Uri, passphrase: String): Int =
        backupManager.exportEncryptedBackup(outputUri, passphrase)

    suspend fun restoreEncryptedBackup(inputUri: Uri, passphrase: String): Int =
        backupManager.restoreEncryptedBackup(inputUri, passphrase)
}
