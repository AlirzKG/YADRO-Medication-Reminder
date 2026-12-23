package com.yadro.app.notifications

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.yadro.app.Graph
import java.util.concurrent.TimeUnit

/**
 * Daily background maintenance:
 * 1. generate upcoming dose rows (60-day horizon) for every active medication
 * 2. turn overdue pending doses into UNCONFIRMED
 * 3. re-schedule the exact alarms
 */
class DailyWorker(context: Context, params: androidx.work.WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            Graph.get(applicationContext).maintainer.runMaintenance()
            Result.success()
        } catch (e: Exception) {
            Log.w("YadroDailyWorker", "maintenance failed", e)
            Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_NAME = "yadro_daily_maintenance"
        private const val ONESHOT_NAME = "yadro_maintenance_now"

        fun enqueuePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<DailyWorker>(24, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, request
            )
        }

        fun enqueueOneTime(context: Context) {
            val request = OneTimeWorkRequestBuilder<DailyWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                ONESHOT_NAME, ExistingWorkPolicy.REPLACE, request
            )
        }
    }
}
