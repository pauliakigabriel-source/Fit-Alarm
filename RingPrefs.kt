package com.fitalarm.app.data

import android.content.Context

/** Estado mínimo persistido para o alarme sobreviver a reinício do serviço pelo sistema. */
class RingPrefs(context: Context) {
    private val sp = context.getSharedPreferences("fitalarm_runtime", Context.MODE_PRIVATE)

    var activeAlarmId: Int
        get() = sp.getInt(KEY_ACTIVE, -1)
        set(value) { sp.edit().putInt(KEY_ACTIVE, value).apply() }

    var ringStartedAt: Long
        get() = sp.getLong(KEY_STARTED, 0L)
        set(value) { sp.edit().putLong(KEY_STARTED, value).apply() }

    fun clear() {
        sp.edit().remove(KEY_ACTIVE).remove(KEY_STARTED).apply()
    }

    private companion object {
        const val KEY_ACTIVE = "active_alarm_id"
        const val KEY_STARTED = "ring_started_at"
    }
}
