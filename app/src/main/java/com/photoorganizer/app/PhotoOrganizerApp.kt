package com.photoorganizer.app

import android.app.Application
import com.photoorganizer.app.data.db.AppDatabase
import com.photoorganizer.app.data.prefs.AppSettingsRepository
import com.photoorganizer.app.domain.cloud.CloudVisionClient
import com.photoorganizer.app.domain.scanner.IncrementalScanWorker
import com.photoorganizer.app.domain.scanner.OnDeviceAnalyzer
import com.photoorganizer.app.domain.scanner.PhotoScanManager
import com.photoorganizer.app.domain.sync.AlbumSyncManager
import com.photoorganizer.app.domain.update.GitHubUpdateChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PhotoOrganizerApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val settingsRepository: AppSettingsRepository by lazy { AppSettingsRepository(this) }
    val cloudVisionClient: CloudVisionClient by lazy { CloudVisionClient() }
    val onDeviceAnalyzer: OnDeviceAnalyzer by lazy { OnDeviceAnalyzer(this) }

    val scanManager: PhotoScanManager by lazy {
        PhotoScanManager(
            context = this,
            database = database,
            settingsRepository = settingsRepository,
            analyzer = onDeviceAnalyzer,
            cloudClient = cloudVisionClient
        )
    }

    val syncManager: AlbumSyncManager by lazy {
        AlbumSyncManager(
            context = this,
            database = database
        )
    }

    val updateChecker: GitHubUpdateChecker by lazy { GitHubUpdateChecker() }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            database.ensureDefaultCategoriesSeeded()
            val settings = settingsRepository.getSettingsOnce()
            IncrementalScanWorker.schedule(this@PhotoOrganizerApp, settings.autoBackgroundScanEnabled)
        }
    }
}
