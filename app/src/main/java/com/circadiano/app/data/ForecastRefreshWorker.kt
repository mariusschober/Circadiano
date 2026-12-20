package com.circadiano.app.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.circadiano.app.widget.AndroidWidgetInventory
import com.circadiano.app.widget.WidgetRefreshCoordinator
import com.circadiano.app.widget.WidgetRefreshResult
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ManualRefreshWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val installed = AndroidWidgetInventory(applicationContext).installed()
        if (!installed.needsPrimaryBitmap) return Result.success()
        val result = WidgetRefreshCoordinator(applicationContext).refresh(forceNetwork = true)
        return if (result == WidgetRefreshResult.FAILED) Result.failure() else Result.success()
    }
}

class ForecastRefreshWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = when (
        WidgetRefreshCoordinator(applicationContext).refresh(forceNetwork = false, allowNetwork = true)
    ) {
        WidgetRefreshResult.UPDATED, WidgetRefreshResult.NO_WIDGETS -> Result.success()
        WidgetRefreshResult.FAILED -> Result.retry()
    }
}

class WidgetLocalRefreshWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = when (
        WidgetRefreshCoordinator(applicationContext).refresh(forceNetwork = false, allowNetwork = false)
    ) {
        WidgetRefreshResult.UPDATED, WidgetRefreshResult.NO_WIDGETS -> Result.success()
        WidgetRefreshResult.FAILED -> Result.retry()
    }
}

object BackgroundWidgetWork {
    const val WORK_NAME = "circadiano-widget-refresh"
    const val NETWORK_WORK_NAME = "circadiano-widget-provider-refresh"

    fun requestManual(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "circadiano-manual-refresh", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<ManualRefreshWorker>().build(),
        )
    }

    private val scheduling = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    fun reconcile(context: Context) {
        val app = context.applicationContext as com.circadiano.app.CircadianoApplication
        scheduling.launch {
            lock.withLock {
                val provider = app.container.preferences.preferences.first().forecastProvider
                schedule(app, provider)
            }
        }
    }

    private fun schedule(context: Context, provider: ForecastProvider) {
        val manager = WorkManager.getInstance(context)
        val installed = AndroidWidgetInventory(context).installed()
        if (!installed.needsPeriodicUpdate) {
            manager.cancelUniqueWork(WORK_NAME)
            manager.cancelUniqueWork(NETWORK_WORK_NAME)
            return
        }
        val localRequest = PeriodicWorkRequestBuilder<WidgetLocalRefreshWorker>(30, TimeUnit.MINUTES)
            .build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, localRequest)
        if (!installed.needsNetwork || !provider.allowsBackgroundNetwork) {
            manager.cancelUniqueWork(NETWORK_WORK_NAME)
            return
        }
        val networkRequest = PeriodicWorkRequestBuilder<ForecastRefreshWorker>(3, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        manager.enqueueUniquePeriodicWork(NETWORK_WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, networkRequest)
    }
}
