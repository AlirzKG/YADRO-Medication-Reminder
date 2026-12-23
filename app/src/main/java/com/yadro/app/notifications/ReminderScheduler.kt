package com.yadro.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.yadro.app.data.db.dao.DoseDao
import com.yadro.app.data.db.dao.MedicationDao
import com.yadro.app.data.db.entity.Medication
import com.yadro.app.data.db.entity.ScheduledDose
import com.yadro.app.data.repository.AppPrefs
import com.yadro.app.data.repository.MedicationRepository
import com.yadro.app.data.repository.PreferencesRepository
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId

/**
 * Schedules one exact alarm per upcoming dose with AlarmManager. Alarms are
 * re-scheduled after reboot, time changes, edits and app start. The receiver
 * validates each alarm against the database before notifying, so alarms of
 * deleted/paused/already-handled doses never produce duplicate notifications.
 *
 * Exact alarms require the exact-alarm permission; when it is unavailable
 * (and only then) we fall back to inexact `setWindow` alarms.
 */
class ReminderScheduler(
    private val context: Context,
    private val doseDao: DoseDao,
    private val medicationDao: MedicationDao,
    private val prefs: PreferencesRepository
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    companion object {
        const val EXTRA_DOSE_ID = "com.yadro.app.extra.DOSE_ID"
        const val EXTRA_MED_ID = "com.yadro.app.extra.MED_ID"
        const val EXTRA_REPEAT_COUNT = "com.yadro.app.extra.REPEAT_COUNT"
        const val ACTION_SHOW = "com.yadro.app.action.SHOW_REMINDER"
        const val ACTION_TAKE = "com.yadro.app.action.TAKE_DOSE"
        const val ACTION_SKIP = "com.yadro.app.action.SKIP_DOSE"

        /** Maximum number of reminder repeats for one unconfirmed dose. */
        const val REPEAT_MAX = 3

        fun requestCodeFor(medId: Long, day: Long, minutes: Int, repeat: Int = 0): Int =
            ("yadro|$medId|$day|$minutes|$repeat").hashCode()

        fun notificationIdFor(medId: Long, day: Long, minutes: Int): Int =
            requestCodeFor(medId, day, minutes)
    }

    private val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun showPendingIntent(medId: Long, doseId: Long, repeat: Int): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ACTION_SHOW)
            .putExtra(EXTRA_DOSE_ID, doseId)
            .putExtra(EXTRA_MED_ID, medId)
            .putExtra(EXTRA_REPEAT_COUNT, repeat)
        // A distinct request code per repeat count so follow-up reminders do
        // not replace the original alarm PendingIntent.
        val code = "show|$medId|$doseId|$repeat".hashCode()
        return PendingIntent.getBroadcast(context, code, intent, piFlags)
    }

    private fun actionPendingIntent(doseId: Long, action: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(action)
            .putExtra(EXTRA_DOSE_ID, doseId)
        return PendingIntent.getBroadcast(context, "$action|$doseId".hashCode(), intent, piFlags)
    }

    private fun triggerAtMillis(dose: ScheduledDose, leadMinutes: Int): Long {
        val minutes = dose.minutesOfDay
        val at = LocalDate.ofEpochDay(dose.dateEpochDay)
            .atTime(minutes / 60, minutes % 60)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        return at - leadMinutes * 60_000L
    }

    private fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < 31 || alarmManager.canScheduleExactAlarms()

    /** Schedule (or re-schedule) the alarm for one dose. */
    fun scheduleDose(med: Medication, dose: ScheduledDose, appPrefs: AppPrefs) {
        val triggerAt = triggerAtMillis(dose, appPrefs.leadMinutes)
        if (triggerAt <= System.currentTimeMillis()) return
        val pi = showPendingIntent(med.id, dose.id, repeat = 0)
        if (canScheduleExact()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } else {
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, triggerAt, 10 * 60_000L, pi)
        }
    }

    /** One follow-up reminder for a dose that stayed unconfirmed. */
    fun scheduleFollowUp(medId: Long, doseId: Long, repeatCount: Int, delayMillis: Long) {
        val pi = showPendingIntent(medId, doseId, repeatCount)
        if (canScheduleExact()) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + delayMillis, pi
            )
        } else {
            alarmManager.setWindow(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + delayMillis,
                5 * 60_000L,
                pi
            )
        }
    }

    fun cancelNotification(context: Context, medId: Long, day: Long, minutes: Int) {
        NotificationHelper.cancel(context, notificationIdFor(medId, day, minutes))
    }

    /**
     * Rebuild alarms for the next 48 upcoming doses from the current database
     * state. Stale alarms still fire but are silently validated away by the
     * receiver (dose missing / not pending / medication paused).
     */
    suspend fun rescheduleFromDb() {
        val appPrefs = prefs.first()
        val today = LocalDate.now()
        val nowMin = MedicationRepository.nowMinutes()
        val upcoming = doseDao.upcoming(today.toEpochDay(), nowMin, 48)
        val medById = medicationDao.getAll().associateBy { it.id }
        for (dose in upcoming) {
            val med = medById[dose.medicationId] ?: continue
            if (!med.isActive || !med.reminderEnabled) continue
            scheduleDose(med, dose, appPrefs)
        }
    }
}
