package com.klearjournal.core.data

import android.content.Context
import com.klearjournal.core.data.backup.JournalBackupManager
import com.klearjournal.core.data.local.JournalDatabase
import com.klearjournal.core.data.media.PrivateMediaStore
import com.klearjournal.core.data.prefs.JournalPreferences
import com.klearjournal.core.data.repository.JournalRepository
import com.klearjournal.core.rustbridge.JournalCryptoEngine

class JournalDataGraph private constructor(
    val repository: JournalRepository,
) {
    companion object {
        fun create(
            context: Context,
            cryptoEngine: JournalCryptoEngine,
        ): JournalDataGraph {
            val appContext = context.applicationContext
            val db = JournalDatabase.create(appContext)
            val mediaStore = PrivateMediaStore(appContext)
            val prefs = JournalPreferences(appContext)
            val backupManager = JournalBackupManager(
                context = appContext,
                journalDao = db.journalDao(),
                mediaStore = mediaStore,
                cryptoEngine = cryptoEngine,
            )
            val repository = JournalRepository(
                context = appContext,
                journalDao = db.journalDao(),
                mediaStore = mediaStore,
                preferences = prefs,
                backupManager = backupManager,
            )
            return JournalDataGraph(repository = repository)
        }
    }
}
