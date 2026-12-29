package com.klearjournal.core.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class JournalTagCountRow(
    @ColumnInfo(name = "tag_id") val tagId: Long,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "entry_count") val entryCount: Int,
)

@Dao
interface JournalDao {

    @Transaction
    @Query("SELECT * FROM journal_entries ORDER BY is_pinned DESC, entry_date_epoch_day DESC, created_at_ms DESC")
    fun observeAllEntries(): Flow<List<JournalEntryWithRelations>>

    @Transaction
    @Query("SELECT * FROM journal_entries ORDER BY entry_date_epoch_day DESC, created_at_ms DESC")
    suspend fun getAllEntriesSnapshot(): List<JournalEntryWithRelations>

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE entry_id = :entryId")
    suspend fun getEntryById(entryId: Long): JournalEntryWithRelations?

    @Transaction
    @Query("SELECT * FROM journal_entries WHERE entry_date_epoch_day = :epochDay ORDER BY created_at_ms DESC")
    fun observeEntriesByDay(epochDay: Long): Flow<List<JournalEntryWithRelations>>

    @Transaction
    @Query(
        """
        SELECT DISTINCT e.* FROM journal_entries e
        LEFT JOIN entry_tag_cross_ref c ON e.entry_id = c.entry_id
        LEFT JOIN journal_tags t ON c.tag_id = t.tag_id
        WHERE e.entry_id IN (SELECT rowid FROM journal_entries_fts WHERE journal_entries_fts MATCH :ftsQuery)
           OR e.title LIKE '%' || :rawQuery || '%'
           OR e.body LIKE '%' || :rawQuery || '%'
           OR t.name LIKE '%' || :cleanTagQuery || '%'
        ORDER BY e.is_pinned DESC, e.entry_date_epoch_day DESC, e.created_at_ms DESC
        """,
    )
    fun searchEntries(ftsQuery: String, rawQuery: String, cleanTagQuery: String): Flow<List<JournalEntryWithRelations>>

    @Query(
        """
        SELECT t.tag_id, t.name, COUNT(c.entry_id) AS entry_count
        FROM journal_tags t
        LEFT JOIN entry_tag_cross_ref c ON t.tag_id = c.tag_id
        GROUP BY t.tag_id
        ORDER BY t.name COLLATE NOCASE ASC
        """,
    )
    fun observeAllTagsWithCounts(): Flow<List<JournalTagCountRow>>

    @Query("SELECT * FROM journal_tags WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findTagByName(name: String): JournalTagEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntry(entry: JournalEntryEntity): Long

    @Query("UPDATE journal_entries SET is_pinned = NOT is_pinned WHERE entry_id = :entryId")
    suspend fun togglePin(entryId: Long)

    @Query("DELETE FROM journal_entries WHERE entry_id = :entryId")
    suspend fun deleteEntry(entryId: Long)

    @Query("DELETE FROM journal_attachments WHERE entry_id = :entryId")
    suspend fun clearAttachmentsForEntry(entryId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachments(attachments: List<JournalAttachmentEntity>)

    @Query("SELECT COUNT(*) FROM journal_attachments WHERE file_path = :filePath")
    suspend fun countReferencesToFile(filePath: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: JournalTagEntity): Long

    @Query("DELETE FROM entry_tag_cross_ref WHERE entry_id = :entryId")
    suspend fun clearTagsForEntry(entryId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntryTags(refs: List<EntryTagCrossRef>)
}
