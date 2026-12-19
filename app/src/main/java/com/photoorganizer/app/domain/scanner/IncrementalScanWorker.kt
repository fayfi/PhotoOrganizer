package com.photoorganizer.app.domain.scanner

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.photoorganizer.app.PhotoOrganizerApp
import java.util.concurrent.TimeUnit

/**
 * Background incremental scan worker.
 * Constrained to charging + unmetered (Wi-Fi) network; only indexes newly added/modified files.
 */
class IncrementalScanWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? PhotoOrganizerApp ?: return Result.failure()
        val settings = app.settingsRepository.getSettingsOnce()
        if (!settings.autoBackgroundScanEnabled) {
            return Result.success()
        }
        return runCatching {
            app.scanManager.scanPhotos(forceReanalyze = false)
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "photo_organizer_incremental_scan"

        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(UNIQUE_WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiresCharging(true)
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .build()

            val request = PeriodicWorkRequestBuilder<IncrementalScanWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            wm.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
