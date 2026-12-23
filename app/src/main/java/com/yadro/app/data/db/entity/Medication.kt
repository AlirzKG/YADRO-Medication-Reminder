package com.yadro.app.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.yadro.app.data.model.ScheduleType

/**
 * A medication as entered by the user. All schedule fields describe when it
 * repeats; the concrete times of day live in [MedicationTime] rows.
 */
@Entity(tableName = "medications")
data class Medication(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Free-text dosage entered by the user, e.g. "۱ قرص ۵۰۰ میلی‌گرم". */
    val dosage: String,
    val notes: String = "",
    /** Key into the icon library (see ui.components.MedIcons). */
    val iconKey: String = "pill",
    /** Hex color like #247D5B chosen by the user. */
    val colorHex: String = "#247D5B",
    /** Start date (epoch day). Every-N-days schedules count from this date. */
    val startDateEpochDay: Long,
    /** Optional end date (epoch day), null = no end. */
    val endDateEpochDay: Long? = null,
    val scheduleType: ScheduleType = ScheduleType.EVERY_DAY,
    /** Interval for EVERY_N_DAYS (1 for EVERY_DAY, 2 for EVERY_OTHER_DAY). */
    val intervalDays: Int = 1,
    /** ISO weekday numbers (1=Mon..7=Sun) for SPECIFIC_WEEKDAYS, comma separated. */
    val weekdays: String = "",
    val reminderEnabled: Boolean = true,
    /** Paused medications generate no new doses. */
    val isActive: Boolean = true,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    val weekdaySet: Set<Int>
        get() = weekdays.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
}
