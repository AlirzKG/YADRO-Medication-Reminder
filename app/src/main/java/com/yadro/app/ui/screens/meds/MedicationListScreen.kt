package com.yadro.app.ui.screens.meds

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yadro.app.Graph
import com.yadro.app.data.db.entity.Medication
import com.yadro.app.data.db.entity.ScheduledDose
import com.yadro.app.domain.jalali.JalaliCalendar
import com.yadro.app.domain.schedule.ScheduleEngine
import com.yadro.app.ui.components.EmptyState
import com.yadro.app.ui.components.MedIcon
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class MedRow(val med: Medication, val nextDose: ScheduledDose?)

class MedicationListViewModel(private val container: com.yadro.app.AppContainer) : ViewModel() {

    val rows: StateFlow<List<MedRow>> =
        container.medicationRepository.observeMedications()
            .map { meds ->
                meds.map { med ->
                    MedRow(med, container.medicationRepository.nextDose(med.id))
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicationListScreen(
    onAddMedication: () -> Unit,
    onOpenMedication: (Long) -> Unit
) {
    val context = LocalContext.current
    val vm: MedicationListViewModel = viewModel(
        factory = viewModelFactory {
            initializer { MedicationListViewModel(Graph.get(context)) }
        }
    )
    val rows by vm.rows.collectAsStateWithLifecycle()

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddMedication,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "افزودن دارو")
            }
        }
    ) { padding ->
        if (rows.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                ScreenTitle()
                EmptyState(
                    icon = Icons.Outlined.Medication,
                    title = "هنوز دارویی ثبت نکرده‌اید",
                    subtitle = "با دکمهٔ زیر اولین دارویتان را اضافه کنید؛ یادرو برنامهٔ مصرف و یادآوری‌ها را خودکار می‌سازد."
                )
                Row(
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onAddMedication) {
                        Text("افزودن داروی جدید")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 18.dp)
            ) {
                item {
                    ScreenTitle()
                }
                items(rows.size) { index ->
                    val row = rows[index]
                    MedicationCard(row, onOpenMedication)
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }
}

@Composable
private fun ScreenTitle() {
    Column(Modifier.padding(top = 14.dp)) {
        Text("داروهای من", style = MaterialTheme.typography.headlineMedium)
        Text(
            "مدیریت همهٔ داروها و برنامه‌های مصرف",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MedicationCard(row: MedRow, onOpenMedication: (Long) -> Unit) {
    val med = row.med
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clickable { onOpenMedication(med.id) }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp)
        ) {
            MedIcon(med)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    med.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (med.dosage.isNotBlank()) {
                    Text(
                        med.dosage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    ScheduleEngine.scheduleSummary(med),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                val nextLine = if (!med.isActive) {
                    "موقتاً متوقف شده"
                } else {
                    row.nextDose?.let { dose ->
                        val date = LocalDate.ofEpochDay(dose.dateEpochDay)
                        val relative = when (date) {
                            LocalDate.now() -> "امروز"
                            LocalDate.now().plusDays(1) -> "فردا"
                            else -> JalaliCalendar.formatDate(date)
                        }
                        "نوبت بعدی: $relative ساعت ${JalaliCalendar.formatTime(dose.minutesOfDay)}"
                    } ?: "نوبت آینده‌ای در افق ۶۰ روز ثبت نشده"
                }
                Text(
                    nextLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!med.isActive) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.outlineVariant
                ) {
                    Text(
                        "متوقف",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}
