package com.fitalarm.app.data

import com.fitalarm.app.alarm.AlarmScheduler
import com.fitalarm.app.domain.StepResult
import kotlinx.coroutines.flow.Flow

class FitRepository(
    private val db: AppDatabase,
    private val scheduler: AlarmScheduler,
) {
    val alarms: Flow<List<AlarmEntity>> = db.alarmDao().observeAll()
    val sessions: Flow<List<WorkoutSessionEntity>> = db.sessionDao().observeSessions()
    val logs: Flow<List<ExerciseLogEntity>> = db.sessionDao().observeLogs()

    suspend fun getAlarm(id: Int): AlarmEntity? = db.alarmDao().getById(id)

    suspend fun saveAlarm(alarm: AlarmEntity): Int {
        val id = db.alarmDao().upsert(alarm).toInt()
        scheduler.schedule(alarm.copy(id = id))
        return id
    }

    suspend fun setEnabled(id: Int, enabled: Boolean) {
        db.alarmDao().setEnabled(id, enabled)
        val alarm = db.alarmDao().getById(id) ?: return
        if (enabled) scheduler.schedule(alarm) else scheduler.cancel(id)
    }

    suspend fun deleteAlarm(id: Int) {
        scheduler.cancel(id)
        db.alarmDao().delete(id)
    }

    /** Reagenda tudo (boot, mudança de fuso/horário, atualização do app). */
    suspend fun rescheduleAll() {
        db.alarmDao().getAll().forEach { if (it.enabled) scheduler.schedule(it) else scheduler.cancel(it.id) }
    }

    /** Chamado quando o alarme dispara: reagenda o próximo ou desativa o alarme de uma vez só. */
    suspend fun onAlarmFired(id: Int): AlarmEntity? {
        val alarm = db.alarmDao().getById(id) ?: return null
        if (alarm.daysMask == 0) db.alarmDao().setEnabled(id, false) else scheduler.schedule(alarm)
        return alarm
    }

    suspend fun saveSession(
        startedAt: Long,
        durationMs: Long,
        alarmId: Int?,
        mode: String,
        completed: Boolean,
        usedFallback: Boolean,
        steps: List<StepResult>,
    ) {
        val summary = if (steps.isEmpty()) {
            if (usedFallback) "MATH" else "NONE"
        } else steps.joinToString(",") { "${it.exercise.name}:${it.amount}" }
        val session = WorkoutSessionEntity(
            startedAt = startedAt,
            durationMs = durationMs,
            alarmId = alarmId,
            mode = mode,
            completed = completed,
            usedFallback = usedFallback,
            summary = summary,
        )
        val logs = steps.map {
            ExerciseLogEntity(
                sessionId = 0,
                exercise = it.exercise.name,
                reps = if (it.exercise.isHold) 0 else it.amount,
                seconds = if (it.exercise.isHold) it.amount else 0,
                timestamp = startedAt,
            )
        }
        db.sessionDao().saveSession(session, logs)
    }
}
