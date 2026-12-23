package com.yadro.app.data.repository

import androidx.room.withTransaction
import com.yadro.app.data.db.YadroDatabase
import com.yadro.app.data.db.entity.DoseHistory
import com.yadro.app.data.model.DoseStatus
import com.yadro.app.domain.schedule.DoseStatusReconciler

/**
 * Recording and correcting dose intake. The scheduled time and the actual
 * confirmation time are always kept separate. No automatic transition ever
 * marks a dose as taken.
 */
class DoseRepository(private val db: YadroDatabase) {

    private val doseDao = db.doseDao()
    private val historyDao = db.doseHistoryDao()

    suspend fun confirm(doseId: Long, source: String = "APP") =
        changeStatus(doseId, DoseStatus.TAKEN, source)

    suspend fun skip(doseId: Long, source: String = "APP") =
        changeStatus(doseId, DoseStatus.SKIPPED, source)

    /** Undo an accidental confirmation / skip. */
    suspend fun reset(doseId: Long, source: String = "APP") =
        changeStatus(doseId, DoseStatus.SCHEDULED, source)

    private suspend fun changeStatus(doseId: Long, newStatus: DoseStatus, source: String) {
        db.withTransaction {
            val dose = doseDao.getById(doseId) ?: return@withTransaction
            if (dose.status == newStatus) return@withTransaction
            val confirmedAt =
                if (newStatus == DoseStatus.TAKEN) System.currentTimeMillis() else null
            doseDao.setStatus(doseId, newStatus, confirmedAt)
            historyDao.insert(
                DoseHistory(
                    medicationId = dose.medicationId,
                    doseId = dose.id,
                    dateEpochDay = dose.dateEpochDay,
                    minutesOfDay = dose.minutesOfDay,
                    previousStatus = dose.status,
                    newStatus = newStatus,
                    source = source,
                    actionAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    /** Convert overdue pending doses to UNCONFIRMED. Returns how many changed. */
    suspend fun reconcile(source: String = "AUTO"): Int =
        DoseStatusReconciler.reconcile(doseDao, historyDao, source = source)
}
