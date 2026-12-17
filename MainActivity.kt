package com.fitalarm.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.fitalarm.app.alarm.AlarmService
import com.fitalarm.app.alarm.Notifier
import com.fitalarm.app.ui.nav.FitAlarmNav
import com.fitalarm.app.ui.theme.FitAlarmTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent { FitAlarmTheme { FitAlarmNav() } }
    }

    override fun onStart() {
        super.onStart()
        // Alarme tocando: abrir o app leva direto ao desafio. Não existe "desligar" aqui dentro.
        val prefs = applicationContext.appContainer.ringPrefs
        val active = prefs.activeAlarmId
        if (active >= 0) {
            val age = System.currentTimeMillis() - prefs.ringStartedAt
            if (age > AlarmService.MAX_RING_MS + 60_000L) prefs.clear() // resto de uma execução antiga
            else startActivity(Notifier.ringIntent(this, active))
        }
    }
}
