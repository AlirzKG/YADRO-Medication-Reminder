package com.yadro.app

import android.app.Application
import com.yadro.app.notifications.DailyWorker
import com.yadro.app.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class YadroApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        // Initialize the dependency graph first
        val container = Graph.get(this)
        // Channels with safe defaults, synchronously (needed before any notify)
        NotificationHelper.ensureChannels(this)
        // Then align the alarm channel with the user's saved preferences
        // (sound on/off, vibration on/off) — supported channel re-creation.
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val prefs = container.prefs.first()
                NotificationHelper.ensureReminderChannel(
                    applicationContext,
                    prefs.soundEnabled,
                    prefs.vibrationEnabled
                )
            }
        }
        // Daily background maintenance (dose horizon + reconcile + alarms)
        DailyWorker.enqueuePeriodic(this)
    }
}
