package com.fitalarm.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.fitalarm.app.domain.AlarmIntensity
import com.fitalarm.app.domain.Challenge
import com.fitalarm.app.domain.ChallengeStep
import com.fitalarm.app.domain.Difficulty
import com.fitalarm.app.domain.ToneCatalog

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val hour: Int,
    val minute: Int,
    /** bit0 = segunda ... bit6 = domingo. 0 = alarme de uma única vez. */
    val daysMask: Int,
    val enabled: Boolean = true,
    val label: String = "",
    val difficulty: String = Difficulty.MEDIUM.name,
    /** Ex.: "PUSH_UP:10,SQUAT:10,PLANK:30". */
    val challengeSpec: String,
    val tone: String = ToneCatalog.DEFAULT,
    val intensity: String = AlarmIntensity.MEDIUM.name,
    val vibrate: Boolean = true,
    val allowFallback: Boolean = true,
) {
    fun steps(): List<ChallengeStep> = Challenge.decode(challengeSpec)
}

@Entity(tableName = "workout_sessions")
data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val durationMs: Long,
    val alarmId: Int?,
    val mode: String,
    val completed: Boolean,
    val usedFallback: Boolean,
    val summary: String,
)

@Entity(tableName = "exercise_logs")
data class ExerciseLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exercise: String,
    val reps: Int,
    val seconds: Int,
    val timestamp: Long,
)
