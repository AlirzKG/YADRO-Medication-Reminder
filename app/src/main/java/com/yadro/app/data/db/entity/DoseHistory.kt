package com.yadro.app.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.yadro.app.data.model.DoseStatus

/**
 * Immutable audit trail of every status change of a dose.
 * Editing a schedule never rewrites these records.
 */
@Entity(
    tableName = "dose_history",
    indices = [Index("medicationId"), Index("doseId"), Index("actionAtMillis")]
)
data class DoseHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicationId: Long,
    val doseId: Long?,
    val dateEpochDay: Long,
    val minutesOfDay: Int,
    val previousStatus: DoseStatus?,
    val newStatus: DoseStatus,
    /** APP | NOTIFICATION | AUTO | RESTORE */
    val source: String,
    val actionAtMillis: Long
)
