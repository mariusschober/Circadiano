package com.circadiano.app.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.circadiano.app.widget.AndroidWidgetInventory
import com.circadiano.app.widget.WidgetRefreshCoordinator
import com.circadiano.app.widget.WidgetRefreshResult
import java.util.concurrent.TimeUnit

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

    fun setEnabled(context: Context, enabled: Boolean) {
        val manager = WorkManager.getInstance(context)
        val shouldRun = enabled && AndroidWidgetInventory(context).installed().any
        if (!shouldRun) {
            manager.cancelUniqueWork(WORK_NAME)
            manager.cancelUniqueWork(NETWORK_WORK_NAME)
            return
        }
        val localRequest = PeriodicWorkRequestBuilder<WidgetLocalRefreshWorker>(30, TimeUnit.MINUTES)
            .build()
        val networkRequest = PeriodicWorkRequestBuilder<ForecastRefreshWorker>(1, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, localRequest)
        manager.enqueueUniquePeriodicWork(NETWORK_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, networkRequest)
    }
}

/** Kept for existing settings call sites; it can never schedule work without an installed widget. */
object BackgroundRefresh {
    fun update(context: Context, enabled: Boolean) = BackgroundWidgetWork.setEnabled(context, enabled)
}
