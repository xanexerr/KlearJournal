package com.klearjournal.core.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.klearjournal.core.model.JournalAttachment
import com.klearjournal.core.model.JournalEntry
import com.klearjournal.core.model.JournalMood
import com.klearjournal.core.model.JournalTag

@Entity(
    tableName = "journal_entries",
    indices = [
        Index(value = ["entry_date_epoch_day"]),
        Index(value = ["mood"]),
        Index(value = ["is_pinned", "entry_date_epoch_day"]),
    ],
)
data class JournalEntryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "entry_id")
    val entryId: Long = 0,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "body")
    val body: String,
    @ColumnInfo(name = "mood")
    val mood: String?,
    @ColumnInfo(name = "entry_date_epoch_day")
    val entryDateEpochDay: Long,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long,
    @ColumnInfo(name = "is_pinned")
    val isPinned: Boolean = false,
    @ColumnInfo(name = "location_label")
    val locationLabel: String? = null,
)

@Fts4(contentEntity = JournalEntryEntity::class)
@Entity(tableName = "journal_entries_fts")
data class JournalEntryFtsEntity(
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "body")
    val body: String,
)

@Entity(
    tableName = "journal_attachments",
    foreignKeys = [
        ForeignKey(
            entity = JournalEntryEntity::class,
            parentColumns = ["entry_id"],
            childColumns = ["entry_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("entry_id"), Index("sha256")],
)
data class JournalAttachmentEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "attachment_id")
    val attachmentId: Long = 0,
    @ColumnInfo(name = "entry_id")
    val entryId: Long,
    @ColumnInfo(name = "file_path")
    val filePath: String,
    @ColumnInfo(name = "sha256")
    val sha256: String,
    @ColumnInfo(name = "width")
    val width: Int,
    @ColumnInfo(name = "height")
    val height: Int,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,
)

@Entity(tableName = "journal_tags")
data class JournalTagEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "tag_id")
    val tagId: Long = 0,
    @ColumnInfo(name = "name")
    val name: String,
)

@Entity(
    tableName = "entry_tag_cross_ref",
    primaryKeys = ["entry_id", "tag_id"],
    foreignKeys = [
        ForeignKey(
            entity = JournalEntryEntity::class,
            parentColumns = ["entry_id"],
            childColumns = ["entry_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = JournalTagEntity::class,
            parentColumns = ["tag_id"],
            childColumns = ["tag_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("tag_id")],
)
data class EntryTagCrossRef(
    @ColumnInfo(name = "entry_id")
    val entryId: Long,
    @ColumnInfo(name = "tag_id")
    val tagId: Long,
)

data class JournalEntryWithRelations(
    @Embedded val entry: JournalEntryEntity,
    @Relation(
        parentColumn = "entry_id",
        entityColumn = "entry_id",
    )
    val attachments: List<JournalAttachmentEntity>,
    @Relation(
        parentColumn = "entry_id",
        entityColumn = "tag_id",
        associateBy = Junction(EntryTagCrossRef::class),
    )
    val tags: List<JournalTagEntity>,
)

fun JournalEntryWithRelations.toDomain(): JournalEntry = JournalEntry(
    entryId = entry.entryId,
    title = entry.title,
    body = entry.body,
    mood = JournalMood.fromCode(entry.mood),
    entryDateEpochDay = entry.entryDateEpochDay,
    createdAtMs = entry.createdAtMs,
    updatedAtMs = entry.updatedAtMs,
    isPinned = entry.isPinned,
    locationLabel = entry.locationLabel,
    attachments = attachments.sortedBy { it.sortOrder }.map {
        JournalAttachment(
            attachmentId = it.attachmentId,
            entryId = it.entryId,
            filePath = it.filePath,
            sha256 = it.sha256,
            width = it.width,
            height = it.height,
            sortOrder = it.sortOrder,
        )
    },
    tags = tags.sortedBy { it.name.lowercase() }.map {
        JournalTag(tagId = it.tagId, name = it.name)
    },
)
