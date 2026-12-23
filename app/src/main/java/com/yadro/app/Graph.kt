package com.yadro.app

import android.content.Context
import com.yadro.app.data.db.YadroDatabase
import com.yadro.app.data.repository.BackupRepository
import com.yadro.app.data.repository.DoseRepository
import com.yadro.app.data.repository.MedicationRepository
import com.yadro.app.data.repository.PreferencesRepository
import com.yadro.app.domain.schedule.DoseMaintainer
import com.yadro.app.notifications.ReminderScheduler

/**
 * Simple manual dependency container (no DI framework needed for this size).
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val db: YadroDatabase = YadroDatabase.build(appContext)
    val prefs: PreferencesRepository = PreferencesRepository(appContext)
    val scheduler: ReminderScheduler =
        ReminderScheduler(appContext, db.doseDao(), db.medicationDao(), prefs)
    val medicationRepository: MedicationRepository = MedicationRepository(db, scheduler)
    val doseRepository: DoseRepository = DoseRepository(db)
    val backupRepository: BackupRepository =
        BackupRepository(appContext, db, medicationRepository, scheduler)
    val maintainer: DoseMaintainer = DoseMaintainer(appContext)
}

object Graph {
    @Volatile
    private var container: AppContainer? = null

    fun get(context: Context): AppContainer =
        container ?: synchronized(this) {
            container ?: AppContainer(context.applicationContext).also { container = it }
        }
}
