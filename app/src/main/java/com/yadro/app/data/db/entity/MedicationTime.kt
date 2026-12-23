package com.yadro.app.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One reminder time of a medication.
 * weekday == null  -> applies to every scheduled day (supports multiple times per day).
 * weekday != null  -> applies only to that ISO weekday (custom weekly times).
 */
@Entity(
    tableName = "medication_times",
    foreignKeys = [
        ForeignKey(
            entity = Medication::class,
            parentColumns = ["id"],
            childColumns = ["medicationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("medicationId")]
)
data class MedicationTime(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationId: Long,
    /** Minutes since midnight, 0..1439. */
    val minutesOfDay: Int,
    /** ISO weekday number (1=Mon..7=Sun) or null for "every scheduled day". */
    val weekday: Int? = null
)
