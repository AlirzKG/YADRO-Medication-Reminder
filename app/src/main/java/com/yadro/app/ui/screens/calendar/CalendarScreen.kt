package com.yadro.app.ui.screens.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yadro.app.Graph
import com.yadro.app.data.model.DoseStatus
import com.yadro.app.data.repository.MedicationRepository
import com.yadro.app.domain.jalali.JalaliCalendar
import com.yadro.app.ui.components.DoseCard
import com.yadro.app.ui.components.DoseWithMed
import com.yadro.app.ui.components.EmptyState
import com.yadro.app.ui.components.SectionHeader
import com.yadro.app.ui.theme.statusColor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

data class CalendarUiState(
    val jalaliYear: Int = 1404,
    val jalaliMonth: Int = 1,
    val selectedDay: LocalDate = LocalDate.now(),
    val monthDoses: Map<Long, List<DoseWithMed>> = emptyMap(),
    val gregorianHint: Boolean = false
)

class CalendarViewModel(private val container: com.yadro.app.AppContainer) : ViewModel() {

    private val today = LocalDate.now()
    private val todayJalali = JalaliCalendar.fromLocalDate(today)

    private val _state = MutableStateFlow(
        CalendarUiState(
            jalaliYear = todayJalali.year,
            jalaliMonth = todayJalali.month,
            selectedDay = today,
            gregorianHint = true
        )
    )
    val state: StateFlow<CalendarUiState> = _state

    init {
        reload()
    }

    fun prevMonth() = shift(-1)
    fun nextMonth() = shift(1)

    fun prevYear() {
        _state.value = _state.value.copy(jalaliYear = _state.value.jalaliYear - 1)
        reload()
    }

    fun nextYear() {
        _state.value = _state.value.copy(jalaliYear = _state.value.jalaliYear + 1)
        reload()
    }

    fun selectDay(date: LocalDate) {
        _state.value = _state.value.copy(selectedDay = date)
    }

    private fun shift(deltaMonths: Int) {
        val s = _state.value
        var y = s.jalaliYear
        var m = s.jalaliMonth + deltaMonths
        if (m < 1) { m = 12; y -= 1 }
        if (m > 12) { m = 1; y += 1 }
        _state.value = s.copy(jalaliYear = y, jalaliMonth = m)
        reload()
    }

    private fun reload() {
        viewModelScope.launch {
            val s = _state.value
            val start = JalaliCalendar.monthStart(s.jalaliYear, s.jalaliMonth)
            val len = JalaliCalendar.monthLength(s.jalaliYear, s.jalaliMonth)
            val end = start.plusDays((len - 1).toLong())
            val doses = container.db.doseDao().between(start.toEpochDay(), end.toEpochDay())
            val meds = container.db.medicationDao().getAll().associateBy { it.id }
            val grouped = doses
                .mapNotNull { dose -> meds[dose.medicationId]?.let { DoseWithMed(dose, it) } }
                .groupBy { it.dose.dateEpochDay }
            _state.value = s.copy(monthDoses = grouped)
        }
    }

    fun confirm(doseId: Long) = viewModelScope.launch { container.doseRepository.confirm(doseId) }
    fun skip(doseId: Long) = viewModelScope.launch { container.doseRepository.skip(doseId) }
    fun reset(doseId: Long) = viewModelScope.launch { container.doseRepository.reset(doseId) }
}

@Composable
fun CalendarScreen(onOpenDaily: (Long) -> Unit) {
    val context = LocalContext.current
    val vm: CalendarViewModel = viewModel(
        factory = viewModelFactory { initializer { CalendarViewModel(Graph.get(context)) } }
    )
    val state by vm.state.collectAsStateWithLifecycle()

    val monthLen = JalaliCalendar.monthLength(state.jalaliYear, state.jalaliMonth)
    val firstOfMonth = JalaliCalendar.monthStart(state.jalaliYear, state.jalaliMonth)
    val firstColumn = JalaliCalendar.WEEKDAY_ORDER.indexOf(firstOfMonth.dayOfWeek.value)
    val today = LocalDate.now()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
    ) {
        Text("تقویم", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 14.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
        ) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = vm::prevMonth) {
                        Icon(
                            Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                            contentDescription = "ماه قبل"
                        )
                    }
                    Text(
                        "${JalaliCalendar.MONTH_NAMES[state.jalaliMonth - 1]} ${JalaliCalendar.formatNumber(state.jalaliYear)}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                    IconButton(onClick = vm::nextMonth) {
                        Icon(
                            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = "ماه بعد"
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = vm::prevYear) { Text("− سال") }
                    Text(
                        "سال ${JalaliCalendar.formatNumber(state.jalaliYear)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = vm::nextYear) { Text("+ سال") }
                }

                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (wd in JalaliCalendar.WEEKDAY_ORDER) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(
                                JalaliCalendar.WEEKDAY_NAMES[wd]!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))

                val rows = (firstColumn + monthLen + 6) / 7
                for (row in 0 until rows) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (col in 0 until 7) {
                            val index = row * 7 + col
                            val day = index - firstColumn + 1
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1.1f)
                                    .padding(2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (day in 1..monthLen) {
                                    val date = JalaliCalendar.toLocalDate(state.jalaliYear, state.jalaliMonth, day)
                                    val doses = state.monthDoses[date.toEpochDay()].orEmpty()
                                    val isSelected = date == state.selectedDay
                                    val isToday = date == today
                                    DayCell(
                                        day = day,
                                        doses = doses,
                                        isSelected = isSelected,
                                        isToday = isToday,
                                        onClick = { vm.selectDay(date) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val selectedDoses = state.monthDoses[state.selectedDay.toEpochDay()].orEmpty()
            .sortedBy { it.dose.minutesOfDay }

        SectionHeader("روز انتخاب‌شده: ${JalaliCalendar.formatDateWithWeekday(state.selectedDay)}")

        if (selectedDoses.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.EventBusy,
                title = "در این روز دارویی ثبت نشده است",
                subtitle = "اگر دارویی برای این روز برنامه داشته باشد، همین‌جا با وضعیتش نمایش داده می‌شود."
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "${JalaliCalendar.formatNumber(selectedDoses.size)} نوبت در این روز",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { onOpenDaily(state.selectedDay.toEpochDay()) }) {
                    Text("مشاهدهٔ کامل روز")
                }
            }
            selectedDoses.forEach { item ->
                val isFuture = item.dose.dateEpochDay > today.toEpochDay() ||
                    (item.dose.dateEpochDay == today.toEpochDay() &&
                        item.dose.minutesOfDay >= MedicationRepository.nowMinutes())
                DoseCard(
                    item = item,
                    showActions = !isFuture || item.dose.status == DoseStatus.SCHEDULED,
                    onConfirm = { vm.confirm(item.dose.id) },
                    onSkip = { vm.skip(item.dose.id) },
                    onReset = { vm.reset(item.dose.id) },
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun DayCell(
    day: Int,
    doses: List<DoseWithMed>,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit
) {
    val statusColors = doses.map { statusColor(it.dose.status) }.distinct().take(3)
    Box(
        Modifier
            .fillMaxSize()
            .background(
                when {
                    isSelected -> MaterialTheme.colorScheme.primary
                    else -> androidx.compose.ui.graphics.Color.Transparent
                },
                RoundedCornerShape(10.dp)
            )
            .border(
                width = if (isToday && !isSelected) 1.dp else 0.dp,
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Text(
                JalaliCalendar.formatNumber(day),
                style = MaterialTheme.typography.bodyMedium,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface
            )
            if (statusColors.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    statusColors.forEach { color ->
                        Box(
                            Modifier
                                .size(5.dp)
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.onPrimary else color,
                                    CircleShape
                                )
                        )
                    }
                }
            }
        }
    }
}
