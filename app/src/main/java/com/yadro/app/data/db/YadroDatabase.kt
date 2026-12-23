package com.yadro.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.yadro.app.data.db.dao.DoseDao
import com.yadro.app.data.db.dao.DoseHistoryDao
import com.yadro.app.data.db.dao.MedicationDao
import com.yadro.app.data.db.dao.MedicationTimeDao
import com.yadro.app.data.db.entity.DoseHistory
import com.yadro.app.data.db.entity.Medication
import com.yadro.app.data.db.entity.MedicationTime
import com.yadro.app.data.db.entity.ScheduledDose

@Database(
    entities = [
        Medication::class,
        MedicationTime::class,
        ScheduledDose::class,
        DoseHistory::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class YadroDatabase : RoomDatabase() {
    abstract fun medicationDao(): MedicationDao
    abstract fun medicationTimeDao(): MedicationTimeDao
    abstract fun doseDao(): DoseDao
    abstract fun doseHistoryDao(): DoseHistoryDao

    companion object {
        const val DB_NAME = "yadro.db"

        fun build(context: Context): YadroDatabase =
            Room.databaseBuilder(context.applicationContext, YadroDatabase::class.java, DB_NAME)
                .fallbackToDestructiveMigrationOnDowngrade()
                .build()
    }
}
