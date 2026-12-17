package com.fitalarm.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fitalarm.app.appContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1)
        if (id < 0) return
        val appContext = context.applicationContext
        // 1) Toca imediatamente (o serviço carrega os detalhes do alarme sozinho).
        AlarmService.start(appContext, id)
        // 2) Reagenda a próxima ocorrência (ou desativa o alarme de uma única vez).
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                appContext.appContainer.repository.onAlarmFired(id)
            } finally {
                pending.finish()
            }
        }
    }
}
