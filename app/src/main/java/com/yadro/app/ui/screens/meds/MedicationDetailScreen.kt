package com.yadro.app.ui.screens.meds

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.yadro.app.data.db.entity.Medication
import com.yadro.app.data.db.entity.MedicationTime
import com.yadro.app.data.db.entity.ScheduledDose
import com.yadro.app.data.repository.MedicationRepository
import com.yadro.app.domain.jalali.JalaliCalendar
import com.yadro.app.domain.schedule.ScheduleEngine
import com.yadro.app.domain.schedule.startDateLocalDate
import com.yadro.app.ui.components.ConfirmDialog
import com.yadro.app.ui.components.DoseCard
import com.yadro.app.ui.components.DoseWithMed
import com.yadro.app.ui.components.EmptyState
import com.yadro.app.ui.components.MedIcon
import com.yadro.app.ui.components.SectionHeader
import com.yadro.app.ui.components.ScreenHeader
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class MedDetailUiState(
    val med: Medication? = null,
    val times: List<MedicationTime> = emptyList(),
    val upcoming: List<ScheduledDose> = emptyList()
)

class MedicationDetailViewModel(
    private val container: com.yadro.app.AppContainer,
    private val medicationId: Long
) : ViewModel() {

    val state: StateFlow<MedDetailUiState> = combine(
        container.medicationRepository.observeMedication(medicationId),
        container.medicationRepository.observeTimes(medicationId),
        container.db.doseDao().observeUpcomingForMedication(
            medicationId,
            LocalDate.now().toEpochDay(),
            MedicationRepository.nowMinutes(),
            10
        )
    ) { med, times, upcoming ->
        MedDetailUiState(med = med, times = times, upcoming = upcoming)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MedDetailUiState())

    fun confirm(doseId: Long) = viewModelScope.launch { container.doseRepository.confirm(doseId) }
    fun skip(doseId: Long) = viewModelScope.launch { container.doseRepository.skip(doseId) }
    fun reset(doseId: Long) = viewModelScope.launch { container.doseRepository.reset(doseId) }

    fun setActive(active: Boolean) = viewModelScope.launch {
        container.medicationRepository.setActive(medicationId, active)
    }

    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        container.medicationRepository.deleteMedication(medicationId)
        onDone()
    }
}

@Composable
fun MedicationDetailScreen(
    medicationId: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit
) {
    val context = LocalContext.current
    val vm: MedicationDetailViewModel = viewModel(
        key = "medDetail-$medicationId",
        factory = viewModelFactory {
            initializer { MedicationDetailViewModel(Graph.get(context), medicationId) }
        }
    )
    val state by vm.state.collectAsStateWithLifecycle()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showPauseDialog by remember { mutableStateOf(false) }

    val med = state.med
    if (med == null) {
        Column(Modifier.fillMaxSize().padding(18.dp)) {
            ScreenHeader(title = "جزئیات دارو", onBack = onBack)
            EmptyState(
                icon = Icons.Outlined.Delete,
                title = "این دارو وجود ندارد",
                subtitle = "ممکن است حذف شده باشد."
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        ScreenHeader(title = "جزئیات دارو", onBack = onBack)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            MedIcon(med, size = 56)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(med.name, style = MaterialTheme.typography.headlineSmall)
                if (med.dosage.isNotBlank()) {
                    Text(
                        med.dosage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    ScheduleEngine.scheduleSummary(med),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Outlined.Edit, contentDescription = "ویرایش")
            }
            IconButton(onClick = { showDeleteDialog = true }) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = "حذف",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }

        InfoCard(
            title = "اطلاعات برنامه",
            rows = listOf(
                "تاریخ شروع" to JalaliCalendar.formatDateWithWeekday(med.startDateLocalDate()),
                "تاریخ پایان" to (med.endDateEpochDay?.let {
                    JalaliCalendar.formatDate(LocalDate.ofEpochDay(it))
                } ?: "بدون تاریخ پایان"),
                "ساعت‌ها" to formatTimes(state.times),
                "وضعیت" to if (med.isActive) "فعال" else "موقتاً متوقف",
                "یادآوری" to if (med.reminderEnabled) "فعال" else "خاموش"
            )
        )
        if (med.notes.isNotBlank()) {
            SectionHeader("یادداشت")
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    med.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        SectionHeader("مدیریت")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(
                onClick = { showPauseDialog = true },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (med.isActive) "توقف موقت" else "فعال‌سازی مجدد")
            }
            TextButton(
                onClick = { showDeleteDialog = true },
                modifier = Modifier.weight(1f)
            ) {
                Text("حذف دارو", color = MaterialTheme.colorScheme.error)
            }
        }

        SectionHeader("نوبت‌های بعدی (۱۰ نوبت آینده)")
        if (state.upcoming.isEmpty()) {
            Text(
                "نوبت آینده‌ای ثبت نشده است.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            state.upcoming.forEach { dose ->
                DoseCard(
                    item = DoseWithMed(dose, med),
                    showActions = true,
                    onConfirm = { vm.confirm(dose.id) },
                    onSkip = { vm.skip(dose.id) },
                    onReset = { vm.reset(dose.id) },
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }
        }
        Spacer(Modifier.height(40.dp))
    }

    if (showDeleteDialog) {
        ConfirmDialog(
            title = "حذف «${med.name}»؟",
            text = "این دارو و تمام تاریخچهٔ مصرف آن برای همیشه حذف می‌شود. این کار قابل بازگشت نیست.",
            confirmLabel = "حذف",
            destructive = true,
            onConfirm = { vm.delete(onBack) },
            onDismiss = { showDeleteDialog = false }
        )
    }
    if (showPauseDialog) {
        ConfirmDialog(
            title = if (med.isActive) "توقف موقت این دارو؟" else "فعال‌سازی مجدد این دارو؟",
            text = if (med.isActive)
                "یادآوری‌های بعدی این دارو متوقف می‌شوند؛ تاریخچهٔ مصرف شما محفوظ می‌ماند."
            else
                "نوبت‌های آیندهٔ این دارو دوباره ساخته می‌شوند و یادآوری‌ها ادامه پیدا می‌کنند.",
            confirmLabel = if (med.isActive) "توقف" else "فعال‌سازی",
            onConfirm = { vm.setActive(!med.isActive) },
            onDismiss = { showPauseDialog = false }
        )
    }
}

@Composable
private fun formatTimes(times: List<MedicationTime>): String {
    val general = times.filter { it.weekday == null }.map { it.minutesOfDay }
    val specific = times.filter { it.weekday != null }
    val parts = mutableListOf<String>()
    if (general.isNotEmpty()) {
        parts.add(general.sorted().joinToString("، ") { JalaliCalendar.formatTime(it) })
    }
    specific.groupBy { it.weekday!! }.forEach { (wd, list) ->
        parts.add(
            "${JalaliCalendar.WEEKDAY_NAMES[wd]}: " +
                list.map { it.minutesOfDay }.sorted()
                    .joinToString("، ") { JalaliCalendar.formatTime(it) }
        )
    }
    return if (parts.isEmpty()) "—" else parts.joinToString(" • ")
}

@Composable
private fun InfoCard(title: String, rows: List<Pair<String, String>>) {
    SectionHeader(title)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            rows.forEachIndexed { index, (label, value) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(120.dp)
                    )
                    Text(value, style = MaterialTheme.typography.bodyMedium)
                }
                if (index < rows.lastIndex) {
                    Spacer(Modifier.height(2.dp))
                }
            }
        }
    }
}
