package com.yadro.app.ui.screens.settings

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.withTransaction
import com.yadro.app.BuildConfig
import com.yadro.app.Graph
import com.yadro.app.data.model.ThemeMode
import com.yadro.app.data.repository.AppPrefs
import com.yadro.app.ui.components.ConfirmDialog
import com.yadro.app.ui.components.ScreenHeader
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val container: com.yadro.app.AppContainer) : ViewModel() {

    val prefs: StateFlow<AppPrefs> = container.prefs.prefs
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPrefs())

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { container.prefs.setThemeMode(mode) }
    fun setShowGregorian(enabled: Boolean) = viewModelScope.launch {
        container.prefs.setShowGregorian(enabled)
    }

    suspend fun exportBackup(uri: android.net.Uri) =
        runCatching {
            container.appContext.contentResolver.openOutputStream(uri)?.use {
                container.backupRepository.exportBackup(it)
            } ?: error("نمی‌توان فایل را نوشت")
        }

    suspend fun restoreBackup(uri: android.net.Uri): Result<String> = runCatching {
        val input = container.appContext.contentResolver.openInputStream(uri)
            ?: error("نمی‌توان فایل را خواند")
        input.use {
            val result = container.backupRepository.restoreBackup(it)
            "بازیابی انجام شد: ${result.medications} دارو و ${result.doses} نوبت"
        }
    }

    suspend fun exportHistoryCsv(uri: android.net.Uri) =
        runCatching {
            container.appContext.contentResolver.openOutputStream(uri)?.use {
                container.backupRepository.exportHistoryCsv(it)
            } ?: error("نمی‌توان فایل را نوشت")
        }

    fun deleteAllData() = viewModelScope.launch {
        container.db.withTransaction {
            container.db.doseHistoryDao().deleteAll()
            container.db.doseDao().deleteAll()
            container.db.medicationTimeDao().deleteAll()
            container.db.medicationDao().deleteAll()
        }
        container.scheduler.rescheduleFromDb()
    }
}

@Composable
fun SettingsScreen(
    onOpenNotificationSettings: () -> Unit,
    onOpenConnect: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenUpdates: () -> Unit
) {
    val context = LocalContext.current
    val vm: SettingsViewModel = viewModel(
        factory = viewModelFactory { initializer { SettingsViewModel(Graph.get(context)) } }
    )
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let {
            scope.launch {
                val result = vm.exportBackup(it)
                snackbar.showSnackbar(
                    if (result.isSuccess) "فایل پشتیبان ذخیره شد" else "ذخیرهٔ پشتیبان ناموفق بود"
                )
            }
        }
    }
    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let {
            scope.launch {
                val result = vm.exportHistoryCsv(it)
                snackbar.showSnackbar(
                    if (result.isSuccess) "خروجی تاریخچه ذخیره شد" else "خروجی CSV ناموفق بود"
                )
            }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        pendingRestoreUri = uri
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
        ) {
            ScreenHeader(title = "تنظیمات")
            Text(
                "نسخهٔ ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )

            SectionCard(title = "ظاهر", icon = Icons.Outlined.Palette) {
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = prefs.themeMode == ThemeMode.SYSTEM,
                        onClick = { vm.setTheme(ThemeMode.SYSTEM) },
                        label = { Text("سیستم") }
                    )
                    FilterChip(
                        selected = prefs.themeMode == ThemeMode.LIGHT,
                        onClick = { vm.setTheme(ThemeMode.LIGHT) },
                        label = { Text("روشن") }
                    )
                    FilterChip(
                        selected = prefs.themeMode == ThemeMode.DARK,
                        onClick = { vm.setTheme(ThemeMode.DARK) },
                        label = { Text("تاریک") }
                    )
                }
                SwitchRow(
                    title = "نمایش تاریخ میلادی در کنار تاریخ شمسی",
                    checked = prefs.showGregorian,
                    onChange = vm::setShowGregorian
                )
            }

            SectionCard(title = "یادآوری‌ها", icon = Icons.Outlined.Notifications) {
                SettingsActionRow(
                    title = "تنظیمات اعلان‌ها و هشدار",
                    subtitle = "صدا، لرزش، صفحهٔ هشدار تمام‌صفحه، زمان یادآوری و حالت تکرار",
                    icon = Icons.Outlined.Notifications,
                    onClick = onOpenNotificationSettings
                )
            }

            SectionCard(title = "داده‌ها", icon = Icons.Outlined.SettingsBackupRestore) {
                SettingsActionRow(
                    title = "خروجی پشتیبان",
                    subtitle = "ذخیرهٔ همهٔ داروها و تاریخچه در یک فایل JSON",
                    icon = Icons.Outlined.Save,
                    onClick = { exportLauncher.launch("yadro-backup.json") }
                )
                SettingsActionRow(
                    title = "بازیابی پشتیبان",
                    subtitle = "جایگزینی داده‌ها با فایل پشتیبان قبلی",
                    icon = Icons.Outlined.FileUpload,
                    onClick = { restoreLauncher.launch(arrayOf("application/json")) }
                )
                SettingsActionRow(
                    title = "خروجی تاریخچهٔ مصرف (CSV)",
                    subtitle = "فایل متنی برای مطالعه در نرم‌افزارهای جدول",
                    icon = Icons.Outlined.FileDownload,
                    onClick = { csvLauncher.launch("yadro-history.csv") }
                )
                SettingsActionRow(
                    title = "پاک‌کردن همهٔ داده‌ها",
                    subtitle = "حذف کامل داروها، تاریخچه و تنظیمات داده",
                    icon = Icons.Outlined.Delete,
                    destructive = true,
                    onClick = { showDeleteDialog = true }
                )
            }

            SectionCard(title = "ارتباط با یادرو", icon = Icons.AutoMirrored.Outlined.Send) {
                SettingsActionRow(
                    title = "کانال رسمی و پشتیبانی",
                    subtitle = "اخبار، به‌روزرسانی‌ها و ارتباط با پشتیبانی در تلگرام",
                    icon = Icons.AutoMirrored.Outlined.Send,
                    onClick = onOpenConnect
                )
                SettingsActionRow(
                    title = "به‌روزرسانی‌ها و تغییرات نسخه‌ها",
                    subtitle = "تغییرات نسخهٔ فعلی و اعلام نسخه‌های بعدی",
                    icon = Icons.Outlined.SystemUpdate,
                    onClick = onOpenUpdates
                )
                SettingsActionRow(
                    title = "دربارهٔ یادرو",
                    subtitle = "دربارهٔ برنامه، نسخهٔ نصب‌شده و کانال رسمی",
                    icon = Icons.Outlined.Info,
                    onClick = onOpenAbout
                )
            }
            Spacer(Modifier.height(40.dp))
        }
    }

    if (showDeleteDialog) {
        ConfirmDialog(
            title = "پاک‌کردن همهٔ داده‌ها؟",
            text = "همهٔ داروها، نوبت‌ها و تاریخچهٔ مصرف برای همیشه از این دستگاه حذف می‌شود. قبل از ادامه، اگر فایل پشتیبان ندارید یکی بگیرید.",
            confirmLabel = "همه را پاک کن",
            destructive = true,
            onConfirm = {
                vm.deleteAllData()
                scope.launch { snackbar.showSnackbar("همهٔ داده‌ها پاک شد") }
            },
            onDismiss = { showDeleteDialog = false }
        )
    }
    pendingRestoreUri?.let { uri ->
        ConfirmDialog(
            title = "بازیابی پشتیبان",
            text = "همهٔ داده‌های فعلی با محتوای فایل پشتیبان جایگزین می‌شود. ادامه می‌دهید؟",
            confirmLabel = "بازیابی",
            onConfirm = {
                scope.launch {
                    val result = vm.restoreBackup(uri)
                    snackbar.showSnackbar(
                        result.getOrElse { "بازیابی ناموفق بود: ${it.message}" }
                    )
                }
            },
            onDismiss = { pendingRestoreUri = null }
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column(Modifier.padding(top = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = 8.dp)
            )
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(10.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(6.dp), content = content)
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (destructive) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (destructive) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
