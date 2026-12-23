package com.yadro.app.domain.schedule

import android.content.Context
import com.yadro.app.Graph
import java.time.LocalDate

/**
 * One entry point for everything that has to stay consistent over time:
 * dose generation for the 60-day horizon, overdue reconciliation and
 * alarm rescheduling. Runs on app start, after edits, after reboot and
 * once per day via WorkManager.
 */
class DoseMaintainer(private val context: Context) {

    suspend fun runMaintenance(): Boolean {
        val container = Graph.get(context)
        val today = LocalDate.now()
        val medicationDao = container.db.medicationDao()
        val timeDao = container.db.medicationTimeDao()

        val meds = medicationDao.getActive()
        for (med in meds) {
            val times = timeDao.forMedication(med.id)
            container.medicationRepository.generateDoses(med, times, today)
        }
        container.doseRepository.reconcile("AUTO")
        container.scheduler.rescheduleFromDb()
        return true
    }
}
