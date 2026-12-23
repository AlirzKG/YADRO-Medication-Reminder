package com.yadro.app.ui.screens.calendar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.yadro.app.data.db.entity.ScheduledDose
import com.yadro.app.domain.jalali.JalaliCalendar
import com.yadro.app.ui.components.DoseCard
import com.yadro.app.ui.components.DoseWithMed
import com.yadro.app.ui.components.EmptyState
import com.yadro.app.ui.components.ScreenHeader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

data class DailyHistoryUiState(
    val doses: List<DoseWithMed> = emptyList(),
    val showGregorian: Boolean = false
)

/** Full history & correction view of one specific day. */
class DailyHistoryViewModel(
    private val container: com.yadro.app.AppContainer,
    private val epochDay: Long
) : ViewModel() {

    private val _state = MutableStateFlow(DailyHistoryUiState())
    val state: StateFlow<DailyHistoryUiState> = _state

    init {
        viewModelScope.launch {
            val meds = container.db.medicationDao().getAll().associateBy { it.id }
            val prefs = container.prefs.first()
            suspend fun load() {
                val doses: List<ScheduledDose> = container.db.doseDao().forDate(epochDay)
                _state.value = DailyHistoryUiState(
                    doses = doses.mapNotNull { dose ->
                        meds[dose.medicationId]?.let { DoseWithMed(dose, it) }
                    }.sortedBy { it.dose.minutesOfDay },
                    showGregorian = prefs.showGregorian
                )
            }
            load()
            // Keep the view fresh while status changes are made on this screen
            container.db.doseDao().observeForDate(epochDay).collect { _ ->
                load()
            }
        }
    }

    fun confirm(doseId: Long) = viewModelScope.launch { container.doseRepository.confirm(doseId) }
    fun skip(doseId: Long) = viewModelScope.launch { container.doseRepository.skip(doseId) }
    fun reset(doseId: Long) = viewModelScope.launch { container.doseRepository.reset(doseId) }
}

@Composable
fun DailyHistoryScreen(epochDay: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: DailyHistoryViewModel = viewModel(
        key = "daily-$epochDay",
        factory = viewModelFactory {
            initializer { DailyHistoryViewModel(Graph.get(context), epochDay) }
        }
    )
    val state by vm.state.collectAsStateWithLifecycle()
    val date = LocalDate.ofEpochDay(epochDay)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        ScreenHeader(title = "تاریخچهٔ روزانه", onBack = onBack)
        Text(
            JalaliCalendar.formatDateWithWeekday(date),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        if (state.showGregorian) {
            Text(
                JalaliCalendar.formatGregorian(date),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "مصرف‌های این روز را می‌توانید اصلاح کنید؛ زمان برنامه‌ریزی‌شده و زمان ثبت همیشه جدا نگه داشته می‌شوند.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )

        if (state.doses.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.EventNote,
                title = "این روز خالی است",
                subtitle = "هیچ نوبت دوزی برای این تاریخ ثبت نشده است."
            )
        } else {
            state.doses.forEach { item ->
                DoseCard(
                    item = item,
                    showActions = true,
                    onConfirm = { vm.confirm(item.dose.id) },
                    onSkip = { vm.skip(item.dose.id) },
                    onReset = { vm.reset(item.dose.id) },
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}
