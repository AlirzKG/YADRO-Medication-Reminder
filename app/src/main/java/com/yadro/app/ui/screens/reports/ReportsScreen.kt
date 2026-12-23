package com.yadro.app.ui.screens.reports

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.yadro.app.data.db.dao.DoseDao
import com.yadro.app.data.db.entity.Medication
import com.yadro.app.data.model.DoseStatus
import com.yadro.app.domain.jalali.JalaliCalendar
import com.yadro.app.ui.components.EmptyState
import com.yadro.app.ui.components.MedIcon
import com.yadro.app.ui.components.SectionHeader
import com.yadro.app.ui.theme.statusColor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class ReportPeriod { TODAY, WEEK, MONTH, ALL }

data class MedReport(val med: Medication, val taken: Int, val skipped: Int, val unconfirmed: Int) {
    val decided: Int get() = taken + skipped + unconfirmed
    val adherence: Int get() = if (decided == 0) 0 else (taken * 100) / decided
}

data class DayBar(
    val date: LocalDate,
    val taken: Int,
    val skipped: Int,
    val unconfirmed: Int
) {
    val decided: Int get() = taken + skipped + unconfirmed
}

data class ReportsUiState(
    val period: ReportPeriod = ReportPeriod.WEEK,
    val taken: Int = 0,
    val skipped: Int = 0,
    val unconfirmed: Int = 0,
    val days: List<DayBar> = emptyList(),
    val perMed: List<MedReport> = emptyList(),
    val loading: Boolean = true
) {
    val decided: Int get() = taken + skipped + unconfirmed
    val adherence: Int get() = if (decided == 0) 0 else (taken * 100) / decided
    val hasData: Boolean get() = decided > 0
}

/**
 * Reports & statistics, always computed from the *actual recorded* data.
 * An UNCONFIRMED dose is never counted as TAKEN.
 */
class ReportsViewModel(private val container: com.yadro.app.AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(ReportsUiState())
    val state: StateFlow<ReportsUiState> = _state

    init {
        setPeriod(ReportPeriod.WEEK)
    }

    fun setPeriod(period: ReportPeriod) {
        viewModelScope.launch {
            val today = LocalDate.now()
            val (from, to) = when (period) {
                ReportPeriod.TODAY -> today to today
                ReportPeriod.WEEK -> today.minusDays(6) to today
                ReportPeriod.MONTH -> today.minusDays(29) to today
                ReportPeriod.ALL -> LocalDate.ofEpochDay(0) to today
            }
            val counts = container.db.doseDao().countsBetween(from.toEpochDay(), to.toEpochDay())
            val taken = counts.firstOrNull { it.status == DoseStatus.TAKEN }?.count ?: 0
            val skipped = counts.firstOrNull { it.status == DoseStatus.SKIPPED }?.count ?: 0
            val unconfirmed = counts.firstOrNull { it.status == DoseStatus.UNCONFIRMED }?.count ?: 0

            // 7-day chart always shows the last 7 days for context
            val daily = container.db.doseDao().dailyCounts(
                today.minusDays(6).toEpochDay(), today.toEpochDay()
            )
            val days = (6 downTo 0).map { offset ->
                val date = today.minusDays(offset.toLong())
                val rows = daily.filter { it.day == date.toEpochDay() }
                val t = rows.firstOrNull { it.status == DoseStatus.TAKEN }?.count ?: 0
                val s = rows.firstOrNull { it.status == DoseStatus.SKIPPED }?.count ?: 0
                val u = rows.firstOrNull { it.status == DoseStatus.UNCONFIRMED }?.count ?: 0
                DayBar(date, t, s, u)
            }

            val medCounts = container.db.doseDao().medCountsBetween(from.toEpochDay(), to.toEpochDay())
            val meds = container.db.medicationDao().getAll().associateBy { it.id }
            val perMed = meds.values.map { med ->
                val rows = medCounts.filter { it.medicationId == med.id }
                MedReport(
                    med = med,
                    taken = rows.firstOrNull { it.status == DoseStatus.TAKEN }?.count ?: 0,
                    skipped = rows.firstOrNull { it.status == DoseStatus.SKIPPED }?.count ?: 0,
                    unconfirmed = rows.firstOrNull { it.status == DoseStatus.UNCONFIRMED }?.count ?: 0
                )
            }.filter { it.decided > 0 }.sortedByDescending { it.taken }

            _state.value = ReportsUiState(
                period = period,
                taken = taken,
                skipped = skipped,
                unconfirmed = unconfirmed,
                days = days,
                perMed = perMed,
                loading = false
            )
        }
    }
}

@Composable
fun ReportsScreen() {
    val context = LocalContext.current
    val vm: ReportsViewModel = viewModel(
        factory = viewModelFactory { initializer { ReportsViewModel(Graph.get(context)) } }
    )
    val state by vm.state.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp)
    ) {
        item {
            Column(Modifier.padding(top = 14.dp)) {
                Text("گزارش‌ها", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "آمار واقعی مصرف بر اساس ثبت‌های شما",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 12.dp)
            ) {
                FilterChip(
                    selected = state.period == ReportPeriod.TODAY,
                    onClick = { vm.setPeriod(ReportPeriod.TODAY) },
                    label = { Text("امروز") }
                )
                FilterChip(
                    selected = state.period == ReportPeriod.WEEK,
                    onClick = { vm.setPeriod(ReportPeriod.WEEK) },
                    label = { Text("هفته") }
                )
                FilterChip(
                    selected = state.period == ReportPeriod.MONTH,
                    onClick = { vm.setPeriod(ReportPeriod.MONTH) },
                    label = { Text("ماه") }
                )
                FilterChip(
                    selected = state.period == ReportPeriod.ALL,
                    onClick = { vm.setPeriod(ReportPeriod.ALL) },
                    label = { Text("همه") }
                )
            }
        }

        if (!state.hasData) {
            item {
                EmptyState(
                    icon = Icons.Outlined.Insights,
                    title = "هنوز داده‌ای برای گزارش نیست",
                    subtitle = "با ثبت مصرف داروها (تأیید یا رد)، آمار پایبندی شما این‌جا ساخته می‌شود."
                )
            }
        } else {
            item {
                SectionHeader("میزان پایبندی")
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(18.dp)
                    ) {
                        AdherenceRing(state.adherence)
                        Spacer(Modifier.width(18.dp))
                        Column {
                            Text(
                                "${JalaliCalendar.formatNumber(state.taken)} مصرف تأییدشده از ${JalaliCalendar.formatNumber(state.decided)} نوبت",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "${JalaliCalendar.formatNumber(state.skipped)} رد شده • ${JalaliCalendar.formatNumber(state.unconfirmed)} تأیید نشده",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader("۷ روز اخیر")
                SevenDayChart(state.days)
            }

            item { SectionHeader("به تفکیک دارو") }
            items(state.perMed.size) { index ->
                val report = state.perMed[index]
                MedReportRow(report)
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun AdherenceRing(percent: Int) {
    val takenColor = statusColor(DoseStatus.TAKEN)
    val track = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(92.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val inset = stroke / 2
            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke)
            )
            drawArc(
                color = takenColor,
                startAngle = -90f,
                sweepAngle = 360f * percent / 100f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke)
            )
        }
        Text(
            "${JalaliCalendar.formatNumber(percent)}٪",
            style = MaterialTheme.typography.titleLarge
        )
    }
}

@Composable
private fun SevenDayChart(days: List<DayBar>) {
    val takenColor = statusColor(DoseStatus.TAKEN)
    val skippedColor = statusColor(DoseStatus.SKIPPED)
    val unconfirmedColor = statusColor(DoseStatus.UNCONFIRMED)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val maxDecided = days.maxOfOrNull { it.decided }?.coerceAtLeast(1) ?: 1

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                days.forEach { day ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(0.42f)
                                .height(90.dp)
                                .background(trackColor, RoundedCornerShape(6.dp))
                        ) {
                            if (day.decided > 0) {
                                Column(
                                    verticalArrangement = Arrangement.Bottom,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    // stacked segments: taken / skipped / unconfirmed
                                    val totalH = 90.dp * day.decided / maxDecided
                                    val segments = listOf(
                                        Triple(DoseStatus.TAKEN, day.taken, takenColor),
                                        Triple(DoseStatus.SKIPPED, day.skipped, skippedColor),
                                        Triple(DoseStatus.UNCONFIRMED, day.unconfirmed, unconfirmedColor)
                                    ).filter { it.second > 0 }
                                    segments.reversed().forEach { (status, count, color) ->
                                        val h = totalH * count / day.decided
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .height(h)
                                                .background(color)
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            JalaliCalendar.formatNumber(day.date.dayOfMonth),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ChartLegend(statusColor(DoseStatus.TAKEN), "مصرف‌شده")
                ChartLegend(statusColor(DoseStatus.SKIPPED), "ردشده")
                ChartLegend(statusColor(DoseStatus.UNCONFIRMED), "تأییدنشده")
            }
        }
    }
}

@Composable
private fun ChartLegend(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(9.dp)
                .background(color, RoundedCornerShape(3.dp))
        )
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun MedReportRow(report: MedReport) {
    val takenColor = statusColor(DoseStatus.TAKEN)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MedIcon(report.med, size = 38)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        report.med.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${JalaliCalendar.formatNumber(report.taken)} تأیید • ${JalaliCalendar.formatNumber(report.skipped)} رد • ${JalaliCalendar.formatNumber(report.unconfirmed)} تأییدنشده",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "${JalaliCalendar.formatNumber(report.adherence)}٪",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .background(trackColor, RoundedCornerShape(4.dp))
            ) {
                if (report.decided > 0) {
                    Box(
                        Modifier
                            .fillMaxWidth(report.taken.toFloat() / report.decided)
                            .height(8.dp)
                            .background(takenColor, RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    }
}
