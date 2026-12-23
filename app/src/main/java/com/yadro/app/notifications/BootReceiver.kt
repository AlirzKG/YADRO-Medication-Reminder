package com.yadro.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yadro.app.Graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * After reboot, time/timezone changes or an app update, all alarms are gone;
 * the full maintenance routine (dose generation + status reconcile + alarm
 * rescheduling) runs once to restore the reminders.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val relevant = action in setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.intent.action.MY_PACKAGE_REPLACED"
        )
        if (!relevant) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Graph.get(appContext).maintainer.runMaintenance()
            } catch (_: Exception) {
                // Ignored: WorkManager retries maintenance daily anyway.
            } finally {
                pendingResult.finish()
            }
        }
    }
}
