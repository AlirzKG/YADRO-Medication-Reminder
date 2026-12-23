package com.yadro.app.data.repository

import androidx.room.withTransaction
import com.yadro.app.data.db.YadroDatabase
import com.yadro.app.data.db.entity.Medication
import com.yadro.app.data.db.entity.MedicationTime
import com.yadro.app.data.db.entity.ScheduledDose
import com.yadro.app.domain.schedule.DoseStatusReconciler
import com.yadro.app.domain.schedule.ScheduleEngine
import com.yadro.app.notifications.ReminderScheduler
import java.time.LocalDate

/**
 * All medication CRUD operations. Editing a schedule never rewrites history:
 * before regeneration, overdue pending doses become UNCONFIRMED and only
 * future *pending* doses are replaced.
 */
class MedicationRepository(
    private val db: YadroDatabase,
    private val scheduler: ReminderScheduler
) {
    private val medicationDao = db.medicationDao()
    private val timeDao = db.medicationTimeDao()
    private val doseDao = db.doseDao()
    private val historyDao = db.doseHistoryDao()

    fun observeMedications() = medicationDao.observeMedications()
    fun observeMedication(id: Long) = medicationDao.observeMedication(id)
    fun observeTimes(id: Long) = timeDao.observeForMedication(id)

    suspend fun getMedication(id: Long): Medication? = medicationDao.getById(id)
    suspend fun getTimes(id: Long): List<MedicationTime> = timeDao.forMedication(id)
    suspend fun nextDose(id: Long): ScheduledDose? =
        doseDao.nextForMedication(id, LocalDate.now().toEpochDay(), nowMinutes())

    /** Insert or update a medication and rebuild its upcoming doses. */
    suspend fun saveMedication(medication: Medication, times: List<MedicationTime>): Long {
        val today = LocalDate.now()
        val now = System.currentTimeMillis()
        val id = db.withTransaction {
            val prepared = medication.copy(
                createdAtMillis = if (medication.id == 0L) now else medication.createdAtMillis,
                updatedAtMillis = now
            )
            val finalId = if (medication.id == 0L) {
                medicationDao.insert(prepared)
            } else {
                medicationDao.update(prepared)
                medication.id
            }
            timeDao.deleteForMedication(finalId)
            timeDao.insertAll(
                times.distinctBy { it.weekday to it.minutesOfDay }
                    .map { it.copy(id = 0, medicationId = finalId) }
            )
            // 1) overdue pending doses become UNCONFIRMED (with history entries)
            DoseStatusReconciler.reconcile(doseDao, historyDao, today, source = "APP")
            // 2) only *future pending* doses are deleted; TAKEN/SKIPPED/UNCONFIRMED
            //    history is preserved untouched
            doseDao.deleteFutureScheduled(finalId, today.toEpochDay())
            // 3) regenerate from the (possibly new) schedule
            val updated = medicationDao.getById(finalId)
            if (updated != null) {
                generateDoses(updated, timeDao.forMedication(finalId), today)
            }
            finalId
        }
        scheduler.rescheduleFromDb()
        return id
    }

    /**
     * Generate dose rows for the next [horizonDays] days. The unique index on
     * (medicationId, date, minutes) makes duplicate insertion impossible.
     */
    suspend fun generateDoses(
        med: Medication,
        times: List<MedicationTime>,
        today: LocalDate = LocalDate.now(),
        horizonDays: Long = 60
    ): Int {
        val dates = ScheduleEngine.datesFor(med, today, today.plusDays(horizonDays))
        if (dates.isEmpty()) return 0
        val rows = dates.flatMap { date ->
            ScheduleEngine.timesFor(times, date).map { minutes ->
                ScheduledDose(
                    medicationId = med.id,
                    dateEpochDay = date.toEpochDay(),
                    minutesOfDay = minutes
                )
            }
        }
        doseDao.insertAll(rows)
        return rows.size
    }

    /** Pause or resume. Paused medications keep their history but get no future pending doses. */
    suspend fun setActive(id: Long, active: Boolean) {
        val today = LocalDate.now()
        db.withTransaction {
            medicationDao.setActive(id, active, System.currentTimeMillis())
            if (!active) {
                doseDao.deleteFutureScheduled(id, today.toEpochDay())
            } else {
                val med = medicationDao.getById(id)
                if (med != null) generateDoses(med, timeDao.forMedication(id), today)
            }
        }
        scheduler.rescheduleFromDb()
    }

    /** Full delete (including its history) — the UI asks for confirmation first. */
    suspend fun deleteMedication(id: Long) {
        db.withTransaction {
            medicationDao.delete(id)
            historyDao.deleteForMedication(id)
        }
        scheduler.rescheduleFromDb()
    }

    companion object {
        fun nowMinutes(): Int =
            java.time.LocalTime.now().let { it.hour * 60 + it.minute }
    }
}
