package com.fitalarm.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY hour, minute, id")
    fun observeAll(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms")
    suspend fun getAll(): List<AlarmEntity>

    @Query("SELECT * FROM alarms WHERE id = :id")
    suspend fun getById(id: Int): AlarmEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(alarm: AlarmEntity): Long

    @Query("UPDATE alarms SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Int, enabled: Boolean)

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun delete(id: Int)
}

@Dao
abstract class SessionDao {
    @Insert
    abstract suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Insert
    abstract suspend fun insertLogs(logs: List<ExerciseLogEntity>)

    @Transaction
    open suspend fun saveSession(session: WorkoutSessionEntity, logs: List<ExerciseLogEntity>) {
        val id = insertSession(session)
        if (logs.isNotEmpty()) insertLogs(logs.map { it.copy(sessionId = id) })
    }

    @Query("SELECT * FROM workout_sessions ORDER BY startedAt DESC")
    abstract fun observeSessions(): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM exercise_logs ORDER BY timestamp DESC")
    abstract fun observeLogs(): Flow<List<ExerciseLogEntity>>
}
