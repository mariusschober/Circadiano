package com.circadiano.app.data

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.circadiano.app.CircadianoApplication
import com.circadiano.app.ui.buildCircadianoState
import com.circadiano.app.ui.loadProtocolRules
import com.circadiano.app.widget.CircadianoWidgetUpdater
import com.circadiano.core.location.TimezoneFallback
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

class ForecastRefreshWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as CircadianoApplication
        return runCatching {
            val preferences = app.container.preferences.preferences.first()
            val location = preferences.savedLocation ?: TimezoneFallback.current()
            val signals = app.container.signals.recent.first()
            // Cache-fresh load: refreshes from the network only when the 30-minute cache is stale.
            val weather = app.container.weather.load(location, force = false).getOrNull()
            val marine = app.container.marine.load(location, force = false).getOrNull()
            val state = buildCircadianoState(
                container = app.container,
                preferences = preferences,
                signals = signals,
                weather = weather,
                marine = marine,
                protocolRules = loadProtocolRules(app.container),
                locationOverride = location,
            )
            CircadianoWidgetUpdater.updateAll(app, state)
            Result.success()
        }.getOrElse { e ->
            Log.w("ForecastRefreshWorker", "refresh failed", e)
            Result.retry()
        }
    }
}

object BackgroundRefresh {
    private const val WORK_NAME = "circadiano-alert-forecast-refresh"
    @Volatile private var initializedInProcess = false

    fun update(context: Context, enabled: Boolean) {
        if (!enabled) {
            if (initializedInProcess) WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            return
        }
        val manager = WorkManager.getInstance(context)
        initializedInProcess = true
        val request = PeriodicWorkRequestBuilder<ForecastRefreshWorker>(30, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
