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

    fun reconcile(context: Context) {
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
        if (!installed.needsNetwork) {
            manager.cancelUniqueWork(NETWORK_WORK_NAME)
            return
        }
        val networkRequest = PeriodicWorkRequestBuilder<ForecastRefreshWorker>(1, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        manager.enqueueUniquePeriodicWork(NETWORK_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, networkRequest)
    }
}
