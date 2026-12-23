package com.yadro.app.domain.schedule

import com.yadro.app.data.db.entity.Medication
import com.yadro.app.data.db.entity.MedicationTime
import com.yadro.app.data.model.ScheduleType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Pure scheduling engine: given a medication and a date range it returns the
 * concrete dates on which doses occur.
 *
 * Every-N-day schedules (including every-other-day) always count from the
 * medication's original start date using a plain two-calendar-day interval —
 * never from odd/even dates or month lengths. Missed or unconfirmed doses
 * never shift future dates; this engine has no notion of "state" at all.
 */
object ScheduleEngine {

    fun datesFor(med: Medication, from: LocalDate, to: LocalDate): List<LocalDate> {
        if (!med.isActive) return emptyList()
        val start = maxOf(med.startDateLocalDate(), from)
        val end = med.endDateLocalDate()?.let { minOf(it, to) } ?: to
        if (start > end) return emptyList()

        val result = mutableListOf<LocalDate>()
        when (med.scheduleType) {
            ScheduleType.EVERY_DAY -> {
                var d = start
                while (d <= end) { result.add(d); d = d.plusDays(1) }
            }

            ScheduleType.EVERY_OTHER_DAY -> {
                var d = alignToInterval(med, start)
                while (d <= end) { result.add(d); d = d.plusDays(2) }
            }

            ScheduleType.EVERY_N_DAYS -> {
                val interval = med.intervalDays.coerceAtLeast(1)
                var d = alignToInterval(med, start)
                while (d <= end) { result.add(d); d = d.plusDays(interval.toLong()) }
            }

            ScheduleType.SPECIFIC_WEEKDAYS -> {
                val wanted = med.weekdaySet
                var d = start
                while (d <= end) {
                    if (d.dayOfWeek.value in wanted) result.add(d)
                    d = d.plusDays(1)
                }
            }
        }
        return result
    }

    /**
     * First date >= [from] that falls on the medication's interval grid,
     * measured from its original start date.
     */
    private fun alignToInterval(med: Medication, from: LocalDate): LocalDate {
        val interval = when (med.scheduleType) {
            ScheduleType.EVERY_OTHER_DAY -> 2L
            ScheduleType.EVERY_N_DAYS -> med.intervalDays.coerceAtLeast(1).toLong()
            else -> 1L
        }
        val startDate = med.startDateLocalDate()
        val offset = ChronoUnit.DAYS.between(startDate, from)
        val remainder = Math.floorMod(offset, interval)
        return if (remainder == 0L) from else from.plusDays(interval - remainder)
    }

    /**
     * Reminder times that apply on [date]: general times (weekday == null)
     * plus any weekday-specific times. The result is sorted.
     */
    fun timesFor(times: List<MedicationTime>, date: LocalDate): List<Int> {
        val general = times.filter { it.weekday == null }.map { it.minutesOfDay }
        val specific = times.filter { it.weekday == date.dayOfWeek.value }.map { it.minutesOfDay }
        return (general + specific).distinct().sorted()
    }

    /** True if the medication is scheduled on [date] (ignoring reminder times). */
    fun isScheduledOn(med: Medication, date: LocalDate): Boolean =
        datesFor(med, date, date).isNotEmpty()

    /** Human readable summary of the schedule in Persian. */
    fun scheduleSummary(med: Medication): String = when (med.scheduleType) {
        ScheduleType.EVERY_DAY -> "هر روز"
        ScheduleType.EVERY_OTHER_DAY -> "هر روز در میان"
        ScheduleType.EVERY_N_DAYS -> "هر ${com.yadro.app.domain.jalali.JalaliCalendar.formatNumber(med.intervalDays)} روز"
        ScheduleType.SPECIFIC_WEEKDAYS -> {
            val names = med.weekdaySet.sorted().mapNotNull {
                com.yadro.app.domain.jalali.JalaliCalendar.WEEKDAY_NAMES[it]
            }
            if (names.isEmpty()) "روزهای مشخص هفته" else "روزهای " + names.joinToString("، ")
        }
    }
}

fun Medication.startDateLocalDate(): LocalDate = LocalDate.ofEpochDay(startDateEpochDay)

fun Medication.endDateLocalDate(): LocalDate? =
    endDateEpochDay?.let { LocalDate.ofEpochDay(it) }

/** ISO weekday number of a [DayOfWeek] is simply `value` (1=Mon..7=Sun). */
val DayOfWeek.isoNumber: Int get() = value
