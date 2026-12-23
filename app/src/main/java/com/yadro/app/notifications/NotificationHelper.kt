package com.yadro.app.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.yadro.app.R
import com.yadro.app.data.db.entity.Medication
import com.yadro.app.data.db.entity.ScheduledDose
import com.yadro.app.data.repository.AppPrefs
import com.yadro.app.domain.jalali.JalaliCalendar
import com.yadro.app.util.BidiText
import java.time.LocalDate

/**
 * Builds and shows the real Android notifications of YADRO.
 *
 * v1.1.0 changes:
 *  - The reminder channel now uses the ALARM audio usage, so the medication
 *    alarm is audible on the alarm stream (independent of the ringer) while
 *    still fully respecting the user's sound/vibration preferences.
 *  - Full-screen intent support (AlarmActivity) with graceful fallback to a
 *    high-priority heads-up notification when the permission is unavailable.
 *  - Mixed Persian/English text is directionally isolated (BidiText).
 *  - Notification ids uniquely identify one scheduled dose
 *    (medicationId + date + minutes) so cancelling never touches other
 *    medications' notifications.
 */
object NotificationHelper {

    /** v2 channel: alarm-style sound attributes (recreated on pref changes). */
    const val CHANNEL_REMINDERS = "yadro_reminders_v2"
    const val CHANNEL_GENERAL = "yadro_general"

    /** Legacy v1 channel — deleted once during migration. */
    private const val LEGACY_CHANNEL_REMINDERS = "yadro_reminders"

    fun reminderSoundUri(context: Context): Uri =
        RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE)
            ?: Settings.System.DEFAULT_ALARM_ALERT_URI

    fun ensureGeneralChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val general = NotificationChannel(
            CHANNEL_GENERAL,
            context.getString(R.string.channel_general_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_general_desc)
        }
        manager.createNotificationChannel(general)
    }

    /**
     * Create (or re-create) the reminder channel so it matches the user's
     * sound/vibration preferences. Recreating is the only supported way to
     * change a channel's sound/vibration after creation; existing custom
     * user settings of this channel are replaced only when they differ.
     */
    fun ensureReminderChannel(context: Context, soundEnabled: Boolean, vibrationEnabled: Boolean) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.deleteNotificationChannel(LEGACY_CHANNEL_REMINDERS)

        val desiredSound: Uri? = if (soundEnabled) reminderSoundUri(context) else null
        val existing = manager.getNotificationChannel(CHANNEL_REMINDERS)
        if (existing != null &&
            existing.sound?.toString() == desiredSound?.toString() &&
            existing.shouldVibrate() == vibrationEnabled
        ) {
            return // already matching — keep user's channel untouched
        }

        manager.deleteNotificationChannel(CHANNEL_REMINDERS)
        val channel = NotificationChannel(
            CHANNEL_REMINDERS,
            context.getString(R.string.channel_reminders_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_reminders_desc)
            if (desiredSound != null) {
                // USAGE_ALARM => plays on the alarm stream (audible even when
                // the ringer is silent), like an alarm clock — through a fully
                // supported Android mechanism on the notification channel.
                setSound(
                    desiredSound,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            } else {
                setSound(null, null)
            }
            if (vibrationEnabled) {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 650, 400, 650, 400, 1100)
            } else {
                enableVibration(false)
            }
            // Ask Android to let this channel bypass Do Not Disturb. This only
            // takes effect if the user allows it in the channel settings; we
            // never override DND silently.
            setBypassDnd(true)
        }
        manager.createNotificationChannel(channel)
    }

    /** Defaults used on cold start before preferences are read. */
    fun ensureChannels(context: Context) {
        ensureGeneralChannel(context)
        ensureReminderChannel(context, soundEnabled = true, vibrationEnabled = true)
    }

    private fun alarmActivityIntent(context: Context, dose: ScheduledDose, fullScreen: Boolean): PendingIntent =
        PendingIntent.getActivity(
            context,
            ("yadro-alarm|" + dose.id + "|" + fullScreen).hashCode(),
            Intent(context, AlarmActivity::class.java)
                .setAction(
                    if (fullScreen) AlarmActivity.ACTION_LAUNCHED_FULLSCREEN
                    else AlarmActivity.ACTION_OPENED_FROM_NOTIFICATION
                )
                .putExtra(AlarmActivity.EXTRA_DOSE_ID, dose.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun actionIntent(context: Context, doseId: Long, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            ("$action|$doseId").hashCode(),
            Intent(context, ReminderReceiver::class.java)
                .setAction(action)
                .putExtra(ReminderScheduler.EXTRA_DOSE_ID, doseId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /**
     * The medication alarm notification: unique id per scheduled dose,
     * full-screen intent when permitted, mixed-language-safe content.
     */
    fun showAlarmNotification(context: Context, med: Medication, dose: ScheduledDose, prefs: AppPrefs) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val id = ReminderScheduler.notificationIdFor(med.id, dose.dateEpochDay, dose.minutesOfDay)

        val timeText = JalaliCalendar.formatTime(dose.minutesOfDay)
        val dateText = JalaliCalendar.formatDate(LocalDate.ofEpochDay(dose.dateEpochDay))
        val contentLine = BidiText.rtlLine(med.name, med.dosage, timeText)
        val bigText = buildString {
            append(contentLine)
            append('\n').append(BidiText.note(dateText))
            if (med.notes.isNotBlank()) append('\n').append(BidiText.note(med.notes.trim()))
        }

        val canFullScreen =
            if (Build.VERSION.SDK_INT >= 29) manager.canUseFullScreenIntent() else true
        val useFullScreen = canFullScreen && prefs.alarmScreenEnabled

        val builder = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_yadro)
            .setContentTitle(context.getString(R.string.notif_reminder_title))
            .setContentText(contentLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setContentIntent(alarmActivityIntent(context, dose, fullScreen = false))
            .addAction(
                0,
                context.getString(R.string.notif_action_taken),
                actionIntent(context, dose.id, ReminderScheduler.ACTION_TAKE)
            )
            .addAction(
                0,
                context.getString(R.string.notif_action_skipped),
                actionIntent(context, dose.id, ReminderScheduler.ACTION_SKIP)
            )
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setAutoCancel(true)

        if (useFullScreen) {
            builder.setFullScreenIntent(alarmActivityIntent(context, dose, fullScreen = true), true)
        }

        runCatching { manager.notify(id, builder.build()) }
    }

    /** A sample notification so users can verify reminders work on their device. */
    fun showTest(context: Context) {
        val notification = NotificationCompat.Builder(context, CHANNEL_GENERAL)
            .setSmallIcon(R.drawable.ic_stat_yadro)
            .setContentTitle(context.getString(R.string.notif_test_title))
            .setContentText(context.getString(R.string.notif_test_text))
            .setAutoCancel(true)
            .build()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { manager.notify(999_999, notification) }
    }

    fun cancel(context: Context, id: Int) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(id)
    }

    /** Cancel the exact notification of one scheduled dose (fix #1). */
    fun cancelDose(context: Context, dose: ScheduledDose) {
        cancel(context, ReminderScheduler.notificationIdFor(dose.medicationId, dose.dateEpochDay, dose.minutesOfDay))
    }
}
