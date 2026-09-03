package com.circadiano.app.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.circadiano.app.CircadianoApplication
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

class SignalMaintenanceWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        (applicationContext as CircadianoApplication).container.signals.prune()
        Result.success()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        Result.retry()
    }
}

object SignalMaintenance {
    const val WORK_NAME = "circadiano-signal-retention"

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<SignalMaintenanceWorker>(24, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}
