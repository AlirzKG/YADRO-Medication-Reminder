package com.yadro.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.yadro.app.data.db.entity.ScheduledDose
import com.yadro.app.data.model.DoseStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface DoseDao {

    /** IGNORE + unique index => duplicate scheduled doses are impossible. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(doses: List<ScheduledDose>)

    @Query("SELECT * FROM scheduled_doses WHERE id = :id")
    suspend fun getById(id: Long): ScheduledDose?

    @Query("SELECT * FROM scheduled_doses WHERE id = :id")
    fun observeById(id: Long): Flow<ScheduledDose?>

    @Query("SELECT * FROM scheduled_doses WHERE dateEpochDay = :day ORDER BY minutesOfDay")
    fun observeForDate(day: Long): Flow<List<ScheduledDose>>

    @Query("SELECT * FROM scheduled_doses WHERE dateEpochDay = :day ORDER BY minutesOfDay")
    suspend fun forDate(day: Long): List<ScheduledDose>

    @Query("SELECT * FROM scheduled_doses WHERE medicationId = :medId ORDER BY dateEpochDay, minutesOfDay")
    suspend fun forMedication(medId: Long): List<ScheduledDose>

    @Query(
        "SELECT * FROM scheduled_doses WHERE status = 'SCHEDULED' AND " +
            "(dateEpochDay > :today OR (dateEpochDay = :today AND minutesOfDay >= :nowMinutes)) " +
            "ORDER BY dateEpochDay, minutesOfDay LIMIT :limit"
    )
    suspend fun upcoming(today: Long, nowMinutes: Int, limit: Int): List<ScheduledDose>

    @Query(
        "SELECT * FROM scheduled_doses WHERE status = 'SCHEDULED' AND " +
            "(dateEpochDay > :today OR (dateEpochDay = :today AND minutesOfDay >= :nowMinutes)) " +
            "ORDER BY dateEpochDay, minutesOfDay LIMIT :limit"
    )
    fun observeUpcoming(today: Long, nowMinutes: Int, limit: Int): Flow<List<ScheduledDose>>

    @Query(
        "SELECT * FROM scheduled_doses WHERE medicationId = :medId AND status = 'SCHEDULED' AND " +
            "(dateEpochDay > :today OR (dateEpochDay = :today AND minutesOfDay >= :nowMinutes)) " +
            "ORDER BY dateEpochDay, minutesOfDay LIMIT 1"
    )
    suspend fun nextForMedication(medId: Long, today: Long, nowMinutes: Int): ScheduledDose?

    @Query(
        "SELECT * FROM scheduled_doses WHERE medicationId = :medId AND status = 'SCHEDULED' AND " +
            "(dateEpochDay > :today OR (dateEpochDay = :today AND minutesOfDay >= :nowMinutes)) " +
            "ORDER BY dateEpochDay, minutesOfDay LIMIT :limit"
    )
    fun observeUpcomingForMedication(medId: Long, today: Long, nowMinutes: Int, limit: Int): Flow<List<ScheduledDose>>

    @Query(
        "SELECT * FROM scheduled_doses WHERE status = 'SCHEDULED' AND " +
            "(dateEpochDay < :today OR (dateEpochDay = :today AND minutesOfDay < :nowMinutes))"
    )
    suspend fun overdue(today: Long, nowMinutes: Int): List<ScheduledDose>

    @Query("UPDATE scheduled_doses SET status = :status, confirmedAtMillis = :confirmedAt, reminderCount = 0 WHERE id = :id")
    suspend fun setStatus(id: Long, status: DoseStatus, confirmedAt: Long?)

    @Query("UPDATE scheduled_doses SET reminderCount = reminderCount + 1 WHERE id = :id")
    suspend fun incrementReminderCount(id: Long)

    @Query("DELETE FROM scheduled_doses WHERE medicationId = :medId AND status = 'SCHEDULED' AND dateEpochDay >= :fromDay")
    suspend fun deleteFutureScheduled(medId: Long, fromDay: Long)

    @Query(
        "SELECT EXISTS(SELECT 1 FROM scheduled_doses WHERE medicationId = :medId AND dateEpochDay = :day AND minutesOfDay = :minutes)"
    )
    suspend fun exists(medId: Long, day: Long, minutes: Int): Boolean

    @Query("SELECT * FROM scheduled_doses WHERE dateEpochDay BETWEEN :from AND :to ORDER BY dateEpochDay, minutesOfDay")
    suspend fun between(from: Long, to: Long): List<ScheduledDose>

    @Query("SELECT * FROM scheduled_doses")
    suspend fun all(): List<ScheduledDose>

    @Query("DELETE FROM scheduled_doses")
    suspend fun deleteAll()

    // ---- aggregates (POJOs below map by column name) ----

    @Query("SELECT status, COUNT(*) AS count FROM scheduled_doses WHERE dateEpochDay BETWEEN :from AND :to GROUP BY status")
    suspend fun countsBetween(from: Long, to: Long): List<StatusCount>

    @Query("SELECT dateEpochDay AS day, status, COUNT(*) AS count FROM scheduled_doses WHERE dateEpochDay BETWEEN :from AND :to GROUP BY day, status")
    suspend fun dailyCounts(from: Long, to: Long): List<DayStatusCount>

    @Query("SELECT medicationId, status, COUNT(*) AS count FROM scheduled_doses WHERE dateEpochDay BETWEEN :from AND :to GROUP BY medicationId, status")
    suspend fun medCountsBetween(from: Long, to: Long): List<MedStatusCount>
}

data class StatusCount(val status: DoseStatus, val count: Int)
data class DayStatusCount(val day: Long, val status: DoseStatus, val count: Int)
data class MedStatusCount(val medicationId: Long, val status: DoseStatus, val count: Int)
