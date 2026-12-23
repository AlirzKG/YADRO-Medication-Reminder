package com.yadro.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yadro.app.Graph
import com.yadro.app.data.model.DoseStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Fires at every dose reminder.
 *
 * v1.1.0 (fix #1):
 *  - TAKE/SKIP actions are processed only while the dose is still actionable
 *    (SCHEDULED or UNCONFIRMED). A second tap of the same (or the other)
 *    button can no longer re-process the dose; it only dismisses the
 *    notification.
 *  - After any handled action the exact notification of that dose is
 *    cancelled (NotificationManager.cancel with the dose-unique id), so the
 *    reminder disappears immediately from the notification panel while
 *    unrelated medications' notifications remain untouched.
 *
 * Before showing, the dose is validated against the database: deleted,
 * paused, already-handled or stale alarms never produce a notification.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handle(appContext, intent)
            } catch (_: Exception) {
                // A reminder must never crash the process; the next
                // maintenance run re-schedules everything.
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handle(context: Context, intent: Intent) {
        val container = Graph.get(context)
        val doseId = intent.getLongExtra(ReminderScheduler.EXTRA_DOSE_ID, -1L)
        if (doseId <= 0) return

        when (intent.action) {
            ReminderScheduler.ACTION_TAKE -> handleAction(context, container, doseId, isTake = true)
            ReminderScheduler.ACTION_SKIP -> handleAction(context, container, doseId, isTake = false)

            ReminderScheduler.ACTION_SHOW -> {
                val dose = container.db.doseDao().getById(doseId) ?: return
                val med = container.medicationRepository.getMedication(dose.medicationId)
                    ?: return
                val appPrefs = container.prefs.first()

                // Validation before notifying (duplicate/ghost prevention):
                if (dose.status != DoseStatus.SCHEDULED) return
                if (!med.isActive || !med.reminderEnabled) return
                if (!appPrefs.remindersEnabled) return

                NotificationHelper.showAlarmNotification(context, med, dose, appPrefs)
                container.db.doseDao().incrementReminderCount(dose.id)

                // Optional repeat for still-unconfirmed doses
                val nextRepeat = dose.reminderCount + 1
                if (appPrefs.repeatEnabled && nextRepeat < ReminderScheduler.REPEAT_MAX) {
                    container.scheduler.scheduleFollowUp(
                        med.id,
                        dose.id,
                        nextRepeat,
                        appPrefs.repeatIntervalMinutes * 60_000L
                    )
                }
            }
        }
    }

    /**
     * One-shot processing of a notification action button:
     * 1. update the dose status (only when it is still actionable),
     * 2. persist it (DoseRepository writes the dose + history entry),
     * 3. immediately dismiss this dose's notification.
     */
    private suspend fun handleAction(
        context: Context,
        container: com.yadro.app.AppContainer,
        doseId: Long,
        isTake: Boolean
    ) {
        val dose = container.db.doseDao().getById(doseId) ?: return
        val actionable = dose.status == DoseStatus.SCHEDULED || dose.status == DoseStatus.UNCONFIRMED
        if (actionable) {
            if (isTake) {
                container.doseRepository.confirm(doseId, "NOTIFICATION")
            } else {
                container.doseRepository.skip(doseId, "NOTIFICATION")
            }
        }
        // Dismiss this exact notification whether or not the status changed —
        // repeated taps must never keep the reminder alive.
        NotificationHelper.cancelDose(context, dose)
    }
}
