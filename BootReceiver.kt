package com.fitalarm.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fitalarm.app.appContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Reagenda os alarmes após reinício, atualização do app ou mudança de hora/fuso. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) appContext.appContainer.ringPrefs.clear()
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                appContext.appContainer.repository.rescheduleAll()
            } finally {
                pending.finish()
            }
        }
    }
}
