package com.yadro.app.ui.screens.meds

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yadro.app.Graph
import com.yadro.app.data.db.entity.Medication
import com.yadro.app.data.db.entity.MedicationTime
import com.yadro.app.data.model.ScheduleType
import com.yadro.app.domain.jalali.JalaliCalendar
import com.yadro.app.domain.schedule.ScheduleEngine
import com.yadro.app.ui.components.JalaliDatePickerDialog
import com.yadro.app.ui.components.MedIcons
import com.yadro.app.ui.components.ScreenHeader
import com.yadro.app.ui.components.TimeChip
import com.yadro.app.ui.components.TimePickerDialogM3
import com.yadro.app.ui.components.parseMedColor
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Add / edit medication form. Persian date pickers, multiple reminder times,
 * per-weekday times (custom weekly schedule) and all supported schedule types.
 */
class MedicationFormViewModel(
    private val container: com.yadro.app.AppContainer,
    private val medicationId: Long?
) : ViewModel() {

    var name by mutableStateOf("")
    var dosage by mutableStateOf("")
    var notes by mutableStateOf("")
    var iconKey by mutableStateOf("pill")
    var colorHex by mutableStateOf(MedIcons.colorOptions.first())
    var startDate by mutableStateOf(LocalDate.now())
    var hasEndDate by mutableStateOf(false)
    var endDate by mutableStateOf(LocalDate.now().plusDays(7))
    var scheduleType by mutableStateOf(ScheduleType.EVERY_DAY)
    var intervalDays by mutableIntStateOf(2)
    var weekdays by mutableStateOf(emptySet<Int>())
    var times by mutableStateOf(listOf(8 * 60))
    var weekdayTimes by mutableStateOf(emptyMap<Int, List<Int>>())
    var reminderEnabled by mutableStateOf(true)
    var loaded by mutableStateOf(medicationId == null)
        private set
    var saving by mutableStateOf(false)
        private set

    init {
        if (medicationId != null) {
            viewModelScope.launch {
                val med = container.medicationRepository.getMedication(medicationId) ?: return@launch
                val medTimes = container.medicationRepository.getTimes(medicationId)
                name = med.name
                dosage = med.dosage
                notes = med.notes
                iconKey = med.iconKey
                colorHex = med.colorHex
                startDate = LocalDate.ofEpochDay(med.startDateEpochDay)
                hasEndDate = med.endDateEpochDay != null
                endDate = med.endDateEpochDay?.let { LocalDate.ofEpochDay(it) }
                    ?: LocalDate.now().plusDays(7)
                scheduleType = med.scheduleType
                intervalDays = med.intervalDays.coerceIn(2, 30)
                weekdays = med.weekdaySet
                reminderEnabled = med.reminderEnabled
                times = medTimes.filter { it.weekday == null }.map { it.minutesOfDay }
                    .ifEmpty { listOf(8 * 60) }
                weekdayTimes = medTimes.filter { it.weekday != null }
                    .groupBy({ it.weekday!! }, { it.minutesOfDay })
                loaded = true
            }
        }
    }

    fun toggleWeekday(iso: Int) {
        weekdays = if (iso in weekdays) weekdays - iso else weekdays + iso
    }

    fun addTime(minutes: Int) {
        if (minutes !in times) times = times + minutes
    }
    fun removeTime(minutes: Int) {
        times = times - minutes
        if (times.isEmpty()) times = listOf(8 * 60)
    }
    fun addWeekdayTime(iso: Int, minutes: Int) {
        val current = weekdayTimes[iso] ?: emptyList()
        if (minutes in current) return
        weekdayTimes = weekdayTimes + (iso to current + minutes)
    }
    fun removeWeekdayTime(iso: Int, minutes: Int) {
        val current = weekdayTimes[iso] ?: return
        weekdayTimes = weekdayTimes + (iso to current - minutes)
    }

    /** Returns an error message or null when valid. */
    fun validate(): String? {
        if (name.isBlank()) return "نام دارو را وارد کنید"
        if (scheduleType == ScheduleType.SPECIFIC_WEEKDAYS && weekdays.isEmpty())
            return "حداقل یک روز هفته را انتخاب کنید"
        val generalOrSpecific =
            times.isNotEmpty() || weekdayTimes.values.any { it.isNotEmpty() }
        if (!generalOrSpecific) return "حداقل یک ساعت یادآوری لازم است"
        if (hasEndDate && endDate.isBefore(startDate))
            return "تاریخ پایان نمی‌تواند قبل از تاریخ شروع باشد"
        return null
    }

    suspend fun save(): Boolean {
        if (saving) return false
        saving = true
        try {
            val med = Medication(
                id = medicationId ?: 0,
                name = name.trim(),
                dosage = dosage.trim(),
                notes = notes.trim(),
                iconKey = iconKey,
                colorHex = colorHex,
                startDateEpochDay = startDate.toEpochDay(),
                endDateEpochDay = if (hasEndDate) endDate.toEpochDay() else null,
                scheduleType = scheduleType,
                intervalDays = if (scheduleType == ScheduleType.EVERY_N_DAYS) intervalDays
                    else if (scheduleType == ScheduleType.EVERY_OTHER_DAY) 2 else 1,
                weekdays = weekdays.sorted().joinToString(","),
                reminderEnabled = reminderEnabled,
                isActive = true,
                createdAtMillis = System.currentTimeMillis(),
                updatedAtMillis = System.currentTimeMillis()
            )
            val timeRows = times.map { MedicationTime(medicationId = 0, minutesOfDay = it, weekday = null) } +
                weekdayTimes.flatMap { (wd, list) ->
                    list.map { MedicationTime(medicationId = 0, minutesOfDay = it, weekday = wd) }
                }
            // keep original createdAt when editing
            val original = medicationId?.let { container.medicationRepository.getMedication(it) }
            val finalMed = if (original != null) med.copy(createdAtMillis = original.createdAtMillis) else med
            container.medicationRepository.saveMedication(finalMed, timeRows)
            return true
        } finally {
            saving = false
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicationFormScreen(
    medicationId: Long?,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val vm: MedicationFormViewModel = viewModel(
        key = "medForm-${medicationId ?: 0}",
        factory = viewModelFactory {
            initializer { MedicationFormViewModel(Graph.get(context), medicationId) }
        }
    )
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var weekdayTimePickerFor by remember { mutableStateOf<Int?>(null) }

    androidx.compose.material3.Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
        ) {
            ScreenHeader(
                title = if (medicationId == null) "افزودن دارو" else "ویرایش دارو",
                onBack = onDone
            )
            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = vm.name,
                onValueChange = { vm.name = it },
                label = { Text("نام دارو *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = vm.dosage,
                onValueChange = { vm.dosage = it },
                label = { Text("دوز (مثلاً: ۱ قرص ۵۰۰ میلی‌گرم)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = vm.notes,
                onValueChange = { vm.notes = it },
                label = { Text("یادداشت (اختیاری)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            FormLabel("نماد دارو")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MedIcons.options.forEach { option ->
                    val selected = vm.iconKey == option.key
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.clickable { vm.iconKey = option.key }
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                option.icon,
                                contentDescription = option.label,
                                tint = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                option.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            FormLabel("رنگ")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MedIcons.colorOptions.forEach { hex ->
                    val selected = vm.colorHex == hex
                    Surface(
                        shape = CircleShape,
                        color = parseMedColor(hex),
                        modifier = Modifier
                            .size(34.dp)
                            .then(
                                if (selected) Modifier.border(
                                    2.dp, MaterialTheme.colorScheme.onBackground, CircleShape
                                ) else Modifier
                            )
                            .clickable { vm.colorHex = hex }
                    ) {}
                }
            }

            FormLabel("تاریخ شروع")
            DateField(JalaliCalendar.formatDate(vm.startDate)) { showStartPicker = true }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = vm.hasEndDate, onCheckedChange = { vm.hasEndDate = it })
                Spacer(Modifier.width(10.dp))
                Text("دارای تاریخ پایان", style = MaterialTheme.typography.bodyMedium)
            }
            if (vm.hasEndDate) {
                DateField(JalaliCalendar.formatDate(vm.endDate)) { showEndPicker = true }
            }

            FormLabel("نوع برنامهٔ مصرف")
            ScheduleTypeRow(
                title = "هر روز",
                selected = vm.scheduleType == ScheduleType.EVERY_DAY,
                onClick = { vm.scheduleType = ScheduleType.EVERY_DAY }
            )
            ScheduleTypeRow(
                title = "هر روز در میان (از تاریخ شروع: ۱، ۳، ۵، …)",
                selected = vm.scheduleType == ScheduleType.EVERY_OTHER_DAY,
                onClick = { vm.scheduleType = ScheduleType.EVERY_OTHER_DAY }
            )
            ScheduleTypeRow(
                title = "هر چند روز یک‌بار",
                selected = vm.scheduleType == ScheduleType.EVERY_N_DAYS,
                onClick = { vm.scheduleType = ScheduleType.EVERY_N_DAYS }
            )
            if (vm.scheduleType == ScheduleType.EVERY_N_DAYS) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 16.dp)
                ) {
                    OutlinedButton(onClick = { vm.intervalDays = (vm.intervalDays - 1).coerceIn(2, 30) }) { Text("−") }
                    Text(
                        " هر ${JalaliCalendar.formatNumber(vm.intervalDays)} روز ",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    OutlinedButton(onClick = { vm.intervalDays = (vm.intervalDays + 1).coerceIn(2, 30) }) { Text("+") }
                }
            }
            ScheduleTypeRow(
                title = "روزهای مشخص هفته (برنامهٔ هفتگی دلخواه)",
                selected = vm.scheduleType == ScheduleType.SPECIFIC_WEEKDAYS,
                onClick = { vm.scheduleType = ScheduleType.SPECIFIC_WEEKDAYS }
            )
            if (vm.scheduleType == ScheduleType.SPECIFIC_WEEKDAYS) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = 16.dp)
                ) {
                    JalaliCalendar.WEEKDAY_ORDER.forEach { iso ->
                        val selected = iso in vm.weekdays
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.clickable { vm.toggleWeekday(iso) }
                        ) {
                            Text(
                                JalaliCalendar.WEEKDAY_NAMES[iso]!!,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                // Per-weekday reminder times (custom weekly schedule)
                vm.weekdays.sorted().forEach { iso ->
                    val dayTimes = vm.weekdayTimes[iso] ?: emptyList()
                    Column(Modifier.padding(start = 16.dp, top = 8.dp)) {
                        Text(
                            "${JalaliCalendar.WEEKDAY_NAMES[iso]!!}: ساعت ${JalaliCalendar.formatTime(vm.times.firstOrNull() ?: 480)}" +
                                if (dayTimes.isEmpty()) " (پیش‌فرض)" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            dayTimes.forEach { minutes ->
                                TimeChip(minutes) { vm.removeWeekdayTime(iso, minutes) }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.clickable { weekdayTimePickerFor = iso }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Add, contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        " ساعت این روز",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            FormLabel("ساعت‌های یادآوری")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                vm.times.forEach { minutes ->
                    TimeChip(minutes) { vm.removeTime(minutes) }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.clickable { showTimePicker = true }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            " افزودن ساعت",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            Text(
                "می‌توانید چند ساعت در روز تعیین کنید؛ برای روزهای مشخص هفته هم می‌توانید ساعت جداگانه بگذارید.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 14.dp)
            ) {
                Switch(checked = vm.reminderEnabled, onCheckedChange = { vm.reminderEnabled = it })
                Spacer(Modifier.width(10.dp))
                Text("یادآوری این دارو فعال باشد", style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    scope.launch {
                        val error = vm.validate()
                        if (error != null) {
                            snackbar.showSnackbar(error)
                        } else {
                            val ok = runCatching { vm.save() }.getOrElse { e ->
                                snackbar.showSnackbar("ذخیره ممکن نشد: ${e.message}")
                                false
                            }
                            if (ok) onDone()
                        }
                    }
                },
                enabled = vm.loaded && !vm.saving,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(if (vm.saving) "در حال ذخیره…" else "ذخیره")
            }
            Spacer(Modifier.height(90.dp))
        }
    }

    if (showStartPicker) {
        JalaliDatePickerDialog(
            initial = vm.startDate,
            onDismiss = { showStartPicker = false },
            onSelected = {
                vm.startDate = it
                showStartPicker = false
            }
        )
    }
    if (showEndPicker) {
        JalaliDatePickerDialog(
            initial = vm.endDate,
            onDismiss = { showEndPicker = false },
            onSelected = {
                vm.endDate = it
                showEndPicker = false
            }
        )
    }
    if (showTimePicker) {
        TimePickerDialogM3(
            initialMinutes = vm.times.lastOrNull() ?: 480,
            onDismiss = { showTimePicker = false },
            onConfirm = { minutes ->
                vm.addTime(minutes)
                showTimePicker = false
            }
        )
    }
    weekdayTimePickerFor?.let { iso ->
        TimePickerDialogM3(
            initialMinutes = vm.weekdayTimes[iso]?.lastOrNull() ?: 480,
            onDismiss = { weekdayTimePickerFor = null },
            onConfirm = { minutes ->
                vm.addWeekdayTime(iso, minutes)
                weekdayTimePickerFor = null
            }
        )
    }
}

@Composable
private fun FormLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 18.dp, bottom = 8.dp)
    )
}

@Composable
private fun DateField(value: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
        )
    }
}

@Composable
private fun ScheduleTypeRow(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(title, style = MaterialTheme.typography.bodyMedium)
    }
}
