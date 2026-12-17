package com.fitalarm.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.fitalarm.app.MainActivity
import com.fitalarm.app.data.AlarmEntity
import com.fitalarm.app.domain.AlarmTime
import java.time.ZonedDateTime

/**
 * Agenda com AlarmManager.setAlarmClock: é a API para despertadores — dispara mesmo em Doze,
 * aparece como "próximo alarme" no sistema e não depende de otimizações de bateria.
 */
class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun schedule(alarm: AlarmEntity) {
        cancel(alarm.id)
        if (!alarm.enabled) return
        val next = AlarmTime.nextTrigger(alarm.hour, alarm.minute, alarm.daysMask, ZonedDateTime.now()) ?: return
        setExact(alarm.id, next.toInstant().toEpochMilli())
    }

    fun cancel(alarmId: Int) {
        alarmManager.cancel(firePendingIntent(alarmId))
    }

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    private fun setExact(alarmId: Int, triggerAtMillis: Long) {
        val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showPendingIntent())
        try {
            alarmManager.setAlarmClock(info, firePendingIntent(alarmId))
        } catch (e: SecurityException) {
            // Sem permissão de alarme exato: melhor esforço (pode atrasar alguns minutos em Doze).
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, firePendingIntent(alarmId))
        }
    }

    private fun firePendingIntent(alarmId: Int): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(ACTION_FIRE)
            .setData(Uri.parse("fitalarm://alarm/$alarmId"))
            .putExtra(EXTRA_ALARM_ID, alarmId)
        return PendingIntent.getBroadcast(
            context, alarmId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun showPendingIntent(): PendingIntent =
        PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        const val ACTION_FIRE = "com.fitalarm.app.action.FIRE"
        const val EXTRA_ALARM_ID = "alarm_id"
    }
}
