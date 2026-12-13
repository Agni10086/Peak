package com.peak.fitness.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {

    @Query("SELECT * FROM set_log WHERE exerciseId = :exerciseId ORDER BY setIndex ASC")
    fun observeSetLogs(exerciseId: Long): Flow<List<SetLogEntity>>

    @Query("SELECT * FROM set_log WHERE exerciseId = :exerciseId ORDER BY setIndex ASC")
    suspend fun getSetLogs(exerciseId: Long): List<SetLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSetLog(log: SetLogEntity): Long

    @Update
    suspend fun updateSetLog(log: SetLogEntity)

    @Query("DELETE FROM set_log WHERE exerciseId = :exerciseId")
    suspend fun clearSetLogs(exerciseId: Long)

    @Query("DELETE FROM set_log WHERE exerciseId IN (SELECT id FROM exercise WHERE planDate = :date)")
    suspend fun clearSetLogsForDate(date: String)

    @Query(
        "SELECT s.* FROM set_log s INNER JOIN exercise e ON s.exerciseId = e.id " +
            "WHERE e.planDate = :date ORDER BY s.exerciseId ASC, s.setIndex ASC"
    )
    suspend fun setLogsForDate(date: String): List<SetLogEntity>

    @Query(
        "SELECT COUNT(*) FROM set_log s INNER JOIN exercise e ON s.exerciseId = e.id " +
            "WHERE e.planDate = :date AND s.done = 1"
    )
    fun observeDoneSetCount(date: String): Flow<Int>

    @Query(
        "SELECT COUNT(*) FROM set_log s INNER JOIN exercise e ON s.exerciseId = e.id " +
            "WHERE e.planDate = :date AND s.done = 1"
    )
    suspend fun doneSetCount(date: String): Int

    @Insert
    suspend fun insertSession(session: SessionEntity): Long

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Query("SELECT * FROM session WHERE id = :id")
    suspend fun getSession(id: Long): SessionEntity?

    @Query("SELECT * FROM session WHERE date = :date ORDER BY startedAt DESC LIMIT 1")
    suspend fun latestSessionOfDay(date: String): SessionEntity?

    @Query("SELECT * FROM session WHERE status = 'in_progress' ORDER BY startedAt DESC LIMIT 1")
    suspend fun activeSession(): SessionEntity?

    @Query("SELECT * FROM session WHERE status != 'in_progress' ORDER BY date DESC, startedAt DESC")
    fun observeFinishedSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM session WHERE status != 'in_progress' ORDER BY date DESC, startedAt DESC")
    suspend fun finishedSessions(): List<SessionEntity>

    @Query("SELECT * FROM session WHERE date = :date ORDER BY startedAt ASC")
    suspend fun sessionsOfDay(date: String): List<SessionEntity>

    @Query("DELETE FROM session WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("DELETE FROM session")
    suspend fun clearSessions()

    /** 备份用：整库导出。 */
    @Query("SELECT * FROM set_log ORDER BY exerciseId ASC, setIndex ASC")
    suspend fun getAllSetLogs(): List<SetLogEntity>

    @Query("SELECT * FROM session ORDER BY date ASC, startedAt ASC")
    suspend fun getAllSessions(): List<SessionEntity>

    @Query("DELETE FROM set_log")
    suspend fun clearSetLogs()
}