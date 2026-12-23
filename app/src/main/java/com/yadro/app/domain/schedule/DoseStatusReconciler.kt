package com.yadro.app.domain.schedule

import com.yadro.app.data.db.dao.DoseDao
import com.yadro.app.data.db.dao.DoseHistoryDao
import com.yadro.app.data.db.entity.DoseHistory
import com.yadro.app.data.model.DoseStatus
import java.time.LocalDate

/**
 * Turns doses whose scheduled time has passed but which are still SCHEDULED
 * into UNCONFIRMED. This is the only automatic status transition in the app;
 * an unconfirmed dose is never automatically counted as taken.
 */
object DoseStatusReconciler {

    suspend fun reconcile(
        doseDao: DoseDao,
        historyDao: DoseHistoryDao,
        today: LocalDate = LocalDate.now(),
        nowMinutes: Int = java.time.LocalTime.now().let { it.hour * 60 + it.minute },
        source: String = "AUTO"
    ): Int {
        val overdue = doseDao.overdue(today.toEpochDay(), nowMinutes)
        if (overdue.isEmpty()) return 0
        val now = System.currentTimeMillis()
        for (dose in overdue) {
            doseDao.setStatus(dose.id, DoseStatus.UNCONFIRMED, null)
            historyDao.insert(
                DoseHistory(
                    medicationId = dose.medicationId,
                    doseId = dose.id,
                    dateEpochDay = dose.dateEpochDay,
                    minutesOfDay = dose.minutesOfDay,
                    previousStatus = DoseStatus.SCHEDULED,
                    newStatus = DoseStatus.UNCONFIRMED,
                    source = source,
                    actionAtMillis = now
                )
            )
        }
        return overdue.size
    }
}
