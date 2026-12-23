package com.yadro.app.ui.screens.home

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yadro.app.Graph
import com.yadro.app.data.model.DoseStatus
import com.yadro.app.data.repository.AppPrefs
import com.yadro.app.data.repository.MedicationRepository
import com.yadro.app.domain.jalali.JalaliCalendar
import com.yadro.app.ui.components.DoseCard
import com.yadro.app.ui.components.DoseWithMed
import com.yadro.app.ui.components.EmptyState
import com.yadro.app.ui.components.MedIcon
import com.yadro.app.ui.components.SectionHeader
import com.yadro.app.ui.components.StatusBadge
import com.yadro.app.util.greetingFor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class HomeUiState(
    val today: LocalDate = LocalDate.now(),
    val todayDoses: List<DoseWithMed> = emptyList(),
    val upcoming: List<DoseWithMed> = emptyList(),
    val prefs: AppPrefs = AppPrefs()
) {
    val total: Int get() = todayDoses.size
    val taken: Int get() = todayDoses.count { it.dose.status == DoseStatus.TAKEN }
    val skipped: Int get() = todayDoses.count { it.dose.status == DoseStatus.SKIPPED }
    val unconfirmed: Int get() = todayDoses.count { it.dose.status == DoseStatus.UNCONFIRMED }
    val remaining: Int get() = todayDoses.count { it.dose.status == DoseStatus.SCHEDULED }
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val container: com.yadro.app.AppContainer) : ViewModel() {

    private val todayFlow = flow {
        while (true) {
            emit(LocalDate.now())
            delay(30_000)
        }
    }.distinctUntilChanged()

    val state: StateFlow<HomeUiState> = combine(
        todayFlow.flatMapLatest { day ->
            container.db.doseDao().observeForDate(day.toEpochDay())
        },
        container.medicationRepository.observeMedications(),
        todayFlow.flatMapLatest { day ->
            container.db.doseDao().observeUpcoming(
                day.toEpochDay(),
                MedicationRepository.nowMinutes(),
                5
            )
        },
        container.prefs.prefs,
        todayFlow
    ) { doses, meds, upcoming, prefs, today ->
        val medById = meds.associateBy { it.id }
        HomeUiState(
            today = today,
            todayDoses = doses.mapNotNull { dose ->
                medById[dose.medicationId]?.let { DoseWithMed(dose, it) }
            }.sortedBy { it.dose.minutesOfDay },
            upcoming = upcoming.mapNotNull { dose ->
                medById[dose.medicationId]?.let { DoseWithMed(dose, it) }
            },
            prefs = prefs
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        // Refresh horizon + overdue statuses + alarms on every app open
        viewModelScope.launch {
            runCatching { container.maintainer.runMaintenance() }
        }
    }

    fun confirm(doseId: Long) = viewModelScope.launch {
        container.doseRepository.confirm(doseId)
    }

    fun skip(doseId: Long) = viewModelScope.launch {
        container.doseRepository.skip(doseId)
    }

    fun reset(doseId: Long) = viewModelScope.launch {
        container.doseRepository.reset(doseId)
    }
}

fun hasNotificationPermission(context: android.content.Context): Boolean =
    if (Build.VERSION.SDK_INT >= 33) {
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else true

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAddMedication: () -> Unit,
    onOpenMedication: (Long) -> Unit,
    onOpenCalendar: () -> Unit
) {
    val context = LocalContext.current
    val vm: HomeViewModel = viewModel(
        factory = viewModelFactory {
            initializer { HomeViewModel(Graph.get(context)) }
        }
    )
    val state by vm.state.collectAsStateWithLifecycle()

    var notifGranted by remember {
        mutableStateOf(hasNotificationPermission(context))
    }
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notifGranted = granted }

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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp)
        ) {
            item {
                Spacer(Modifier.height(14.dp))
                Text(
                    "${greetingFor(java.time.LocalTime.now().hour)} 👋",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    JalaliCalendar.formatDateWithWeekday(state.today),
                    style = MaterialTheme.typography.headlineMedium
                )
                if (state.prefs.showGregorian) {
                    Text(
                        JalaliCalendar.formatGregorian(state.today),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!notifGranted && Build.VERSION.SDK_INT >= 33) {
                item {
                    Spacer(Modifier.height(14.dp))
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "اعلان‌ها فعال نیستند",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    "برای یادآوری زمان مصرف دارو، اجازهٔ اعلان لازم است.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            TextButton(onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                Text("اجازه دادن")
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(16.dp))
                SummaryCard(state)
            }

            if (state.todayDoses.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.Schedule,
                        title = "امروز دارویی ثبت نشده است",
                        subtitle = "برای شروع، داروهایتان را اضافه کنید تا یادرو در زمان‌های مشخص یادتان بیاورد."
                    )
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(onClick = onAddMedication) {
                            Text("افزودن داروی جدید")
                        }
                    }
                }
            } else {
                item { SectionHeader("برنامهٔ امروز") }
                items(state.todayDoses.size) { index ->
                    val item = state.todayDoses[index]
                    DoseCard(
                        item = item,
                        showActions = true,
                        onConfirm = { vm.confirm(item.dose.id) },
                        onSkip = { vm.skip(item.dose.id) },
                        onReset = { vm.reset(item.dose.id) },
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                }
            }

            if (state.upcoming.isNotEmpty()) {
                item {
                    SectionHeader("نوبت‌های بعدی")
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(vertical = 6.dp)) {
                            state.upcoming.forEach { item ->
                                UpcomingRow(item, onOpenMedication)
                            }
                        }
                    }
                    Spacer(Modifier.height(80.dp))
                }
            } else {
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
    }
}

@Composable
private fun SummaryCard(state: HomeUiState) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StatChip("${state.total}", "کل امروز")
            StatChip("${state.taken}", "مصرف‌شده")
            StatChip("${state.remaining}", "باقی‌مانده")
            StatChip("${state.unconfirmed}", "تأیید نشده")
        }
    }
}

@Composable
private fun StatChip(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
private fun UpcomingRow(item: DoseWithMed, onOpenMedication: (Long) -> Unit) {
    val date = LocalDate.ofEpochDay(item.dose.dateEpochDay)
    val relative = when (date) {
        LocalDate.now() -> "امروز"
        LocalDate.now().plusDays(1) -> "فردا"
        else -> JalaliCalendar.formatDate(date)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenMedication(item.med.id) }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        MedIcon(item.med, size = 38)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.med.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "$relative، ساعت ${JalaliCalendar.formatTime(item.dose.minutesOfDay)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        StatusBadge(item.dose.status)
    }
}
