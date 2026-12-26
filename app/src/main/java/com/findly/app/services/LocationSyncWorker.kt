package com.findly.app.services

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.findly.app.FindlyApplication
import com.findly.app.data.LocationRecordEntity
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class LocationSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FindlyApplication ?: return Result.success()
        val settings = app.preferences.settingsFlow.first()
        if (!settings.isDeviceSharingEnabled) return Result.success()

        val loc = app.discoveryEngine.locationSyncManager.fetchBestLocation()
        val battery = app.discoveryEngine.locationSyncManager.readBatteryPercent()
        if (loc != null) {
            app.database.dao().insertLocationRecord(
                LocationRecordEntity(
                    deviceId = app.crypto.getOrCreateLocalDeviceId(),
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    accuracyMeters = loc.accuracy,
                    batteryPercent = battery.takeIf { it >= 0 },
                    source = "WorkManager (${settings.locationIntervalMinutes}m)",
                    timestampMs = System.currentTimeMillis()
                )
            )
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "findly_periodic_location_sync"

        fun schedule(context: Context, intervalMinutes: Int) {
            val safeMinutes = intervalMinutes.coerceAtLeast(15).toLong()
            val req = PeriodicWorkRequestBuilder<LocationSyncWorker>(safeMinutes, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
