package com.example

import android.app.Application
import com.example.data.repository.CameraSettingsRepository
import com.example.data.repository.ConfigProfileRepository
import com.example.data.repository.MediaStoreRepository

class LuminaCamApp : Application() {
    lateinit var settingsRepository: CameraSettingsRepository
        private set
    lateinit var mediaStoreRepository: MediaStoreRepository
        private set
    lateinit var configProfileRepository: ConfigProfileRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = CameraSettingsRepository(applicationContext)
        mediaStoreRepository = MediaStoreRepository(applicationContext)
        configProfileRepository = ConfigProfileRepository(applicationContext)
    }
}
