package com.hencalo

import android.app.Application
import com.hencalo.data.local.HenCaloDatabase
import com.hencalo.data.local.MealPhotoStorage
import com.hencalo.data.local.SettingsStore
import com.hencalo.data.remote.FirebaseSyncManager
import com.hencalo.data.remote.GeminiAiProvider
import com.hencalo.data.repository.HenCaloRepository
import com.hencalo.tracking.HealthConnectManager

class HenCaloApplication : Application() {
    lateinit var repository: HenCaloRepository
        private set

    lateinit var healthConnectManager: HealthConnectManager
        private set

    override fun onCreate() {
        super.onCreate()
        val database = HenCaloDatabase.getInstance(this)
        val settingsStore = SettingsStore(this)
        val aiProvider = GeminiAiProvider()
        val firebaseSync = FirebaseSyncManager()
        val photoStorage = MealPhotoStorage(this)
        healthConnectManager = HealthConnectManager(this)
        repository = HenCaloRepository(
            db = database,
            settingsStore = settingsStore,
            aiProvider = aiProvider,
            firebaseSync = firebaseSync,
            photoStorage = photoStorage,
            healthConnect = healthConnectManager,
        )
    }
}
