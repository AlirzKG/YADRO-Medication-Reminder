package com.yadro.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.yadro.app.data.db.entity.DoseHistory

@Dao
interface DoseHistoryDao {

    @Insert
    suspend fun insert(entry: DoseHistory)

    @Insert
    suspend fun insertAll(entries: List<DoseHistory>)

    @Query("SELECT * FROM dose_history ORDER BY actionAtMillis DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<DoseHistory>

    @Query("SELECT * FROM dose_history WHERE medicationId = :medId ORDER BY actionAtMillis DESC")
    suspend fun forMedication(medId: Long): List<DoseHistory>

    @Query("DELETE FROM dose_history WHERE medicationId = :medId")
    suspend fun deleteForMedication(medId: Long)

    @Query("DELETE FROM dose_history")
    suspend fun deleteAll()
}
