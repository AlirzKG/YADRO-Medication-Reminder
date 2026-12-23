package com.yadro.app.ui.screens.settings

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yadro.app.Graph
import com.yadro.app.data.repository.AppPrefs
import com.yadro.app.notifications.NotificationHelper
import com.yadro.app.ui.components.ScreenHeader
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NotificationSettingsViewModel(private val container: com.yadro.app.AppContainer) : ViewModel() {

    val prefs: StateFlow<AppPrefs> = container.prefs.prefs
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPrefs())

    fun setRemindersEnabled(enabled: Boolean) = viewModelScope.launch {
        container.prefs.setRemindersEnabled(enabled)
        container.scheduler.rescheduleFromDb()
    }

    /** Sound toggle also rebuilds the alarm channel (supported channel update). */
    fun setSound(enabled: Boolean) = viewModelScope.launch {
        container.prefs.setSoundEnabled(enabled)
        val vibration = container.prefs.first().vibrationEnabled
        NotificationHelper.ensureReminderChannel(container.appContext, enabled, vibration)
    }

    /** Vibration toggle also rebuilds the alarm channel (supported channel update). */
    fun setVibration(enabled: Boolean) = viewModelScope.launch {
        container.prefs.setVibrationEnabled(enabled)
        val sound = container.prefs.first().soundEnabled
        NotificationHelper.ensureReminderChannel(container.appContext, sound, enabled)
    }

    fun setAlarmScreen(enabled: Boolean) = viewModelScope.launch {
        container.prefs.setAlarmScreenEnabled(enabled)
    }

    fun setLeadMinutes(minutes: Int) = viewModelScope.launch {
        container.prefs.setLeadMinutes(minutes)
        container.scheduler.rescheduleFromDb()
    }

    fun setRepeat(enabled: Boolean) = viewModelScope.launch { container.prefs.setRepeatEnabled(enabled) }
    fun setRepeatInterval(minutes: Int) = viewModelScope.launch { container.prefs.setRepeatIntervalMinutes(minutes) }
}

@Composable
fun NotificationSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: NotificationSettingsViewModel = viewModel(
        factory = viewModelFactory { initializer { NotificationSettingsViewModel(Graph.get(context)) } }
    )
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val canExact = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
    } else true

    val canFullScreen = if (Build.VERSION.SDK_INT >= 29) {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .canUseFullScreenIntent()
    } else true

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
        ) {
            ScreenHeader(title = "تنظیمات اعلان‌ها", onBack = onBack)

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            ) {
                Column(Modifier.padding(14.dp)) {
                    SwitchRowSimple(
                        title = "یادآوری‌های دارو",
                        subtitle = "روشن/خاموش کردن همهٔ هشدارهای یادآوری",
                        checked = prefs.remindersEnabled,
                        onChange = vm::setRemindersEnabled
                    )
                    SwitchRowSimple(
                        title = "صدای هشدار",
                        subtitle = "پخش صدا از کانال «هشدار» (مثل زنگ ساعت) هنگام یادآوری",
                        checked = prefs.soundEnabled,
                        onChange = vm::setSound
                    )
                    SwitchRowSimple(
                        title = "لرزش",
                        subtitle = "الگوی لرزش هشدار هنگام یادآوری",
                        checked = prefs.vibrationEnabled,
                        onChange = vm::setVibration
                    )
                }
            }

            // ---- v1.1.0: alarm-style full-screen experience ----
            Column(Modifier.padding(top = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("صفحهٔ هشدار تمام‌صفحه", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    "در زمان مصرف دارو، صفحهٔ هشدار شبیه ساعت هوشمند باز می‌شود: نام دارو، دوز، ساعت، صدای هشدار و دو دکمهٔ مصرف شد / رد شد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Spacer(Modifier.height(10.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        SwitchRowSimple(
                            title = "باز شدن صفحهٔ هشدار",
                            subtitle = if (canFullScreen)
                                "مجوز نمایش تمام‌صفحه فعال است"
                            else
                                "بدون این مجوز، فقط اعلان برجسته (heads-up) نمایش داده می‌شود",
                            checked = prefs.alarmScreenEnabled,
                            onChange = vm::setAlarmScreen
                        )
                        if (!canFullScreen) {
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Outlined.Alarm,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "اجازهٔ «نمایش تمام‌صفحه» از دسترس خارج شده است.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val intent = if (Build.VERSION.SDK_INT >= 34) {
                                            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                                                .setData(Uri.parse("package:${context.packageName}"))
                                        } else {
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                                .setData(Uri.parse("package:${context.packageName}"))
                                        }
                                        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("رفتن به تنظیمات این مجوز") }
                        }
                    }
                }
            }

            Column(Modifier.padding(top = 18.dp)) {
                Text("زمان یادآوری", style = MaterialTheme.typography.titleMedium)
                Text(
                    "اعلان چند دقیقه قبل از زمان مصرف نمایش داده شود؟",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "هم‌زمان", 5 to "۵ دقیقه", 10 to "۱۰ دقیقه", 15 to "۱۵ دقیقه", 30 to "۳۰ دقیقه")
                        .forEach { (minutes, label) ->
                            FilterChip(
                                selected = prefs.leadMinutes == minutes,
                                onClick = { vm.setLeadMinutes(minutes) },
                                label = { Text(label) }
                            )
                        }
                }
            }

            Column(Modifier.padding(top = 18.dp)) {
                Text("تکرار یادآوری", style = MaterialTheme.typography.titleMedium)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "اگر مصرف را تأیید نکنید، یادآوری چند بار تکرار می‌شود (حداکثر ۳ بار).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = prefs.repeatEnabled, onCheckedChange = vm::setRepeat)
                }
                if (prefs.repeatEnabled) {
                    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                        listOf(5 to "هر ۵ دقیقه", 10 to "هر ۱۰ دقیقه", 15 to "هر ۱۵ دقیقه")
                            .forEach { (minutes, label) ->
                                FilterChip(
                                    selected = prefs.repeatIntervalMinutes == minutes,
                                    onClick = { vm.setRepeatInterval(minutes) },
                                    label = { Text(label) }
                                )
                            }
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (canExact) MaterialTheme.colorScheme.surface
                    else MaterialTheme.colorScheme.errorContainer
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp)
            ) {
                Row(Modifier.padding(14.dp)) {
                    Icon(
                        Icons.Outlined.Alarm,
                        contentDescription = null,
                        tint = if (canExact) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            if (canExact) "زمان‌بندی دقیق فعال است"
                            else "زمان‌بندی دقیق در دسترس نیست",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (canExact) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            if (canExact)
                                "هشدارها در زمان تعیین‌شده با دقت بالا نمایش داده می‌شوند."
                            else
                                "بدون این اجازه، هشدارها ممکن است با چند دقیقه تأخیر ارسال شوند. از تنظیمات سیستم اجازهٔ «زمان‌بندی هشدار دقیق» را بدهید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (canExact) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onErrorContainer
                        )
                        if (!canExact) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }) { Text("رفتن به تنظیمات") }
                        }
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
            ) {
                Row(Modifier.padding(14.dp)) {
                    Icon(
                        Icons.Outlined.BatteryAlert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "دربارهٔ حالت بی‌صدا و «مزاحم نشو» (DND)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "صدای هشدار دارو از کانال «هشدار» پخش می‌شود که مثل زنگ ساعت مستقل از حالت بی‌صده است؛ اما هیچ برنامه‌ای نمی‌تواند تنظیمات صدا یا DND شما را بی‌اجازه دور بزند. برای عبور هشدار از حالت «مزاحم نشو»، اندروید باید اجازهٔ آن را در تنظیمات خود کانال بدهد.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                            .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationHelper.CHANNEL_REMINDERS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("تنظیمات کانال یادآوری دارو") }
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
            ) {
                Row(Modifier.padding(14.dp)) {
                    Icon(
                        Icons.Outlined.BatteryAlert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "دربارهٔ بهینه‌سازی باتری",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "برخی سازندگان گوشی (مثل شیائومی، سامسونگ و هوآوی) برای مصرف باتری کمتر، اعلان‌های پس‌زمینه را محدود می‌کنند. اگر یادآوری‌ها را با تأخیر دریافت می‌کنید، یادرو را در تنظیمات باتری دستگاه در فهرست «بدون محدودیت» قرار دهید. هیچ برنامه‌ای نمی‌تواند تضمین کند اعلان روی همهٔ گوشی‌ها دقیقاً سر زمان ارسال شود؛ یادرو بهترین تلاش ممکن را با هشدارهای دقیق اندروید انجام می‌دهد.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    NotificationHelper.ensureGeneralChannel(context)
                    NotificationHelper.showTest(context)
                    scope.launch { snackbar.showSnackbar("اعلان آزمایشی ارسال شد") }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(
                    Icons.Outlined.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.width(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("ارسال اعلان آزمایشی")
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun SwitchRowSimple(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
