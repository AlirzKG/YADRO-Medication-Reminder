package com.yadro.app.notifications

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.yadro.app.Graph
import com.yadro.app.R
import com.yadro.app.data.model.DoseStatus
import com.yadro.app.data.model.ThemeMode
import com.yadro.app.data.repository.AppPrefs
import com.yadro.app.domain.jalali.JalaliCalendar
import com.yadro.app.ui.components.DoseWithMed
import com.yadro.app.ui.components.MedIcon
import com.yadro.app.ui.components.parseMedColor
import com.yadro.app.ui.theme.YadroTheme
import com.yadro.app.util.BidiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * v1.1.0 (fix #2): the full-screen, alarm-clock-style medication reminder.
 *
 * - Launched through the notification's setFullScreenIntent when the device
 *   allows it (screen off / locked); otherwise reachable by tapping the
 *   heads-up notification.
 * - Rings on the ALARM audio stream (audible in silent mode through Android's
 *   supported mechanism) and vibrates — both only when enabled in the
 *   existing YADRO notification preferences.
 * - Always cancels its notification, validates the dose before acting, and
 *   records مصرف شد / رد شد with the NOTIFICATION source.
 */
class AlarmActivity : ComponentActivity() {

    companion object {
        const val EXTRA_DOSE_ID = "com.yadro.app.extra.ALARM_DOSE_ID"
        const val ACTION_LAUNCHED_FULLSCREEN = "com.yadro.app.action.ALARM_FULLSCREEN"
        const val ACTION_OPENED_FROM_NOTIFICATION = "com.yadro.app.action.ALARM_OPEN"

        /**
         * The notification channel plays its one-shot alarm sound at the same
         * moment the full-screen activity may be launched. Delaying our own
         * looping ringtone by this amount avoids double audio; if the OEM
         * suppressed the channel sound we simply start 2s later — still loud,
         * still looping, still on the alarm stream.
         */
        private const val FULLSCREEN_SOUND_DELAY_MS = 2_000L
    }

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private var soundSilencedByUser by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Show over the lock screen and turn the screen on (API 26 flags + 27+ APIs)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        // Short CPU wake lock so sound/vibration are reliable right after launch
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "yadro:alarm").apply {
            acquire(60_000L)
        }

        val doseId = intent.getLongExtra(EXTRA_DOSE_ID, -1L)
        if (doseId <= 0) {
            finish()
            return
        }

        lifecycleScope.launch(Dispatchers.IO) {
            val container = Graph.get(applicationContext)
            val dose = container.db.doseDao().getById(doseId)
            val med = dose?.let { container.medicationRepository.getMedication(it.medicationId) }
            val prefs = container.prefs.first()

            if (dose == null || med == null) {
                finishAndStop()
                return@launch
            }
            // A dose that was already handled (e.g. via the notification
            // buttons) must not ring again — prevent duplicate alarms.
            val actionable = dose.status == DoseStatus.SCHEDULED || dose.status == DoseStatus.UNCONFIRMED

            // The full-screen alarm replaces its notification entirely.
            NotificationHelper.cancelDose(applicationContext, dose)

            if (!actionable || !med.isActive || !med.reminderEnabled || !prefs.remindersEnabled) {
                finishAndStop()
                return@launch
            }

            startAlerting(prefs, launchedFullScreen = isFullScreenLaunch())

            val item = DoseWithMed(dose, med)
            runOnUiThread {
                setContent {
                    AlarmScreen(item, prefs)
                }
            }
        }
    }

    private fun isFullScreenLaunch(): Boolean =
        intent?.action == ACTION_LAUNCHED_FULLSCREEN

    // ---------- alarm audio / vibration ----------

    private fun startAlerting(prefs: AppPrefs, launchedFullScreen: Boolean) {
        val delay = if (launchedFullScreen) FULLSCREEN_SOUND_DELAY_MS else 0L

        if (prefs.soundEnabled) {
            handler.postDelayed({
                if (!isFinishing && !soundSilencedByUser) startRinging(applicationContext)
            }, delay)
        }
        if (prefs.vibrationEnabled) {
            handler.postDelayed({
                if (!isFinishing && !soundSilencedByUser) startVibrating()
            }, delay)
        }
    }

    private fun startRinging(context: Context) {
        if (mediaPlayer != null) return
        runCatching {
            val uri: Uri = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_NOTIFICATION)
                ?: Settings.System.DEFAULT_ALARM_ALERT_URI
            val player = MediaPlayer()
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            player.setDataSource(context, uri)
            player.isLooping = true
            player.prepare()
            player.start()
            mediaPlayer = player
        }
    }

    private fun startVibrating() {
        if (vibrator != null) return
        val vib = if (Build.VERSION.SDK_INT >= 31) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        if (!vib.hasVibrator()) return
        runCatching {
            vib.vibrate(
                VibrationEffect.createWaveform(
                    longArrayOf(0, 650, 400, 650, 400, 1100),
                    0
                )
            )
            vibrator = vib
        }
    }

    private fun stopAlerting() {
        handler.removeCallbacksAndMessages(null)
        runCatching {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        mediaPlayer = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun finishAndStop() {
        stopAlerting()
        runOnUiThread { finish() }
    }

    // ---------- user actions ----------

    private fun onTake(doseId: Long) {
        stopAlerting()
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { Graph.get(applicationContext).doseRepository.confirm(doseId, "NOTIFICATION") }
            runOnUiThread { finish() }
        }
    }

    private fun onSkip(doseId: Long) {
        stopAlerting()
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { Graph.get(applicationContext).doseRepository.skip(doseId, "NOTIFICATION") }
            runOnUiThread { finish() }
        }
    }

    private fun silence() {
        soundSilencedByUser = true
        stopAlerting()
    }

    override fun onPause() {
        // The user navigated away: silence the alarm like the Clock app does
        // when dismissed from another surface. The screen content stays until
        // the activity is destroyed.
        stopAlerting()
        super.onPause()
    }

    override fun onDestroy() {
        stopAlerting()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        super.onDestroy()
    }

    // ---------- UI ----------

    @Composable
    private fun AlarmScreen(item: DoseWithMed, prefs: AppPrefs) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            YadroTheme(themeMode = prefs.themeMode) {
                val med = item.med
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.yadro_mark),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(84.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "یادرو",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(18.dp))
                            Text(
                                contextString(R.string.notif_reminder_title),
                                style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center
                            )

                            Spacer(Modifier.height(18.dp))
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 420.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp)
                                ) {
                                    MedIcon(med, size = 56)
                                    Spacer(Modifier.height(12.dp))
                                    // Mixed Persian/English: every segment is
                                    // bidi-isolated (same helper as notifications)
                                    Text(
                                        BidiText.isolate(med.name),
                                        style = MaterialTheme.typography.headlineSmall,
                                        textAlign = TextAlign.Center
                                    )
                                    if (med.dosage.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            BidiText.isolate(med.dosage),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        BidiText.rtlLine(
                                            JalaliCalendar.formatTime(item.dose.minutesOfDay),
                                            JalaliCalendar.formatDate(LocalDate.ofEpochDay(item.dose.dateEpochDay))
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.secondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            Spacer(Modifier.height(26.dp))
                            Button(
                                onClick = { onTake(item.dose.id) },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 420.dp)
                                    .height(58.dp)
                            ) { Text("مصرف شد", style = MaterialTheme.typography.titleMedium) }
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { onSkip(item.dose.id) },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 420.dp)
                                    .height(58.dp)
                            ) { Text("رد شد", style = MaterialTheme.typography.titleMedium) }

                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                if (!soundSilencedByUser) {
                                    TextButton(onClick = { silence() }) { Text("قطع صدا") }
                                }
                                TextButton(onClick = { stopAlerting(); finish() }) { Text("بستن") }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Compose-side string helper (keeps the string resource access in one place). */
    @Composable
    private fun contextString(resId: Int): String = androidx.compose.ui.res.stringResource(resId)
}
