package com.klearjournal.app

import android.content.Context
import android.util.Log
import com.klearjournal.core.data.JournalDataGraph
import com.klearjournal.core.data.repository.JournalRepository
import com.klearjournal.core.rustbridge.JournalCryptoEngine
import com.klearjournal.core.rustbridge.JournalCryptoEngineFactory

class JournalContainer(context: Context) {
    val cryptoEngine: JournalCryptoEngine = JournalCryptoEngineFactory.create().also {
        Log.i("KlearJournal", "Active crypto engine: ${it.engineName} (nativeRust=${it.isNativeRust})")
    }
    private val dataGraph = JournalDataGraph.create(context, cryptoEngine)
    val repository: JournalRepository = dataGraph.repository
}
