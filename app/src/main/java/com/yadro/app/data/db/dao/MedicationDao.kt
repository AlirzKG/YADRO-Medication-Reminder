package com.yadro.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.yadro.app.data.db.entity.Medication
import com.yadro.app.data.db.entity.MedicationTime
import kotlinx.coroutines.flow.Flow

@Dao
interface MedicationDao {

    @Transaction
    @Query("SELECT * FROM medications ORDER BY isActive DESC, name COLLATE NOCASE")
    fun observeMedications(): Flow<List<Medication>>

    @Query("SELECT * FROM medications WHERE id = :id")
    fun observeMedication(id: Long): Flow<Medication?>

    @Query("SELECT * FROM medications WHERE id = :id")
    suspend fun getById(id: Long): Medication?

    @Query("SELECT * FROM medications WHERE isActive = 1")
    suspend fun getActive(): List<Medication>

    @Query("SELECT * FROM medications")
    suspend fun getAll(): List<Medication>

    @Upsert
    suspend fun upsert(medication: Medication)

    @Insert
    suspend fun insert(medication: Medication): Long

    @Update
    suspend fun update(medication: Medication)

    @Query("UPDATE medications SET isActive = :active, updatedAtMillis = :now WHERE id = :id")
    suspend fun setActive(id: Long, active: Boolean, now: Long)

    @Query("DELETE FROM medications WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM medications")
    suspend fun deleteAll()

    @Insert
    suspend fun insertAll(medications: List<Medication>): List<Long>
}

@Dao
interface MedicationTimeDao {

    @Query("SELECT * FROM medication_times WHERE medicationId = :medId ORDER BY weekday IS NULL DESC, minutesOfDay")
    suspend fun forMedication(medId: Long): List<MedicationTime>

    @Query("SELECT * FROM medication_times")
    suspend fun all(): List<MedicationTime>

    @Query("SELECT * FROM medication_times WHERE medicationId = :medId")
    fun observeForMedication(medId: Long): Flow<List<MedicationTime>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(times: List<MedicationTime>)

    @Query("DELETE FROM medication_times WHERE medicationId = :medId")
    suspend fun deleteForMedication(medId: Long)

    @Query("DELETE FROM medication_times")
    suspend fun deleteAll()

    @Insert
    suspend fun insertAllRaw(times: List<MedicationTime>): List<Long>
}
