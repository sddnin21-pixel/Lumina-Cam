package com.example

import android.app.Application
import com.example.data.repository.AiSettingsRepository
import com.example.data.repository.CameraSettingsRepository
import com.example.data.repository.ConfigProfileRepository
import com.example.data.repository.MediaStoreRepository
import com.example.data.security.SecureKeyStorage

class LuminaCamApp : Application() {
    lateinit var settingsRepository: CameraSettingsRepository
        private set
    lateinit var mediaStoreRepository: MediaStoreRepository
        private set
    lateinit var configProfileRepository: ConfigProfileRepository
        private set
    lateinit var secureKeyStorage: SecureKeyStorage
        private set
    lateinit var aiSettingsRepository: AiSettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        com.example.camera.AppCrashLogger.install(applicationContext)
        settingsRepository = CameraSettingsRepository(applicationContext)
        mediaStoreRepository = MediaStoreRepository(applicationContext)
        configProfileRepository = ConfigProfileRepository(applicationContext)
        secureKeyStorage = SecureKeyStorage(applicationContext)
        aiSettingsRepository = AiSettingsRepository(applicationContext, secureKeyStorage)
    }
}
