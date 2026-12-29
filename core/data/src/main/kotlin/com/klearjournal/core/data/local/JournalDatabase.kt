package com.klearjournal.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        JournalEntryEntity::class,
        JournalEntryFtsEntity::class,
        JournalAttachmentEntity::class,
        JournalTagEntity::class,
        EntryTagCrossRef::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun journalDao(): JournalDao

    companion object {
        fun create(context: Context): JournalDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                JournalDatabase::class.java,
                "klear_journal.db",
            )
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
