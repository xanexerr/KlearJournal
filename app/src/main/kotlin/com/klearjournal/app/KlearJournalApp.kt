package com.klearjournal.app

import android.app.Application

class KlearJournalApp : Application() {
    lateinit var container: JournalContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = JournalContainer(this)
    }
}
