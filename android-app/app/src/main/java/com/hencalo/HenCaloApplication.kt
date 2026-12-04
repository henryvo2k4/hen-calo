package com.hencalo

import android.app.Application
import com.hencalo.data.local.HenCaloDatabase
import com.hencalo.data.local.SettingsStore
import com.hencalo.data.remote.GeminiAiProvider
import com.hencalo.data.repository.HenCaloRepository

class HenCaloApplication : Application() {
    lateinit var repository: HenCaloRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val database = HenCaloDatabase.getInstance(this)
        val settingsStore = SettingsStore(this)
        val aiProvider = GeminiAiProvider()
        repository = HenCaloRepository(database, settingsStore, aiProvider)
    }
}
