package com.fitalarm.app.alarm

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.fitalarm.app.appContainer
import com.fitalarm.app.data.AlarmEntity
import com.fitalarm.app.domain.AlarmIntensity
import com.fitalarm.app.domain.SessionMode
import com.fitalarm.app.domain.ToneCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Mantém o alarme tocando em primeiro plano até a tela de exercícios concluir o desafio.
 * Não há ação de "parar" na notificação: só [stop] (chamado após a validação) encerra o alarme.
 */
class AlarmService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sound: AlarmSoundPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var currentAlarmId = -1
    private var nagJob: Job? = null
    private var failsafeJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = applicationContext.appContainer
        val requested = intent?.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1) ?: -1
        // Reinício pelo sistema (intent nula): retoma o alarme que estava tocando.
        val id = if (requested >= 0) requested else container.ringPrefs.activeAlarmId

        // Obrigatório logo após startForegroundService().
        startInForeground(Notifier.ringNotification(this, if (id >= 0) id else 0))
        if (id < 0) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (currentAlarmId >= 0) return START_STICKY // já tocando; um segundo alarme simultâneo é ignorado
        currentAlarmId = id

        container.ringPrefs.activeAlarmId = id
        if (container.ringPrefs.ringStartedAt == 0L) container.ringPrefs.ringStartedAt = System.currentTimeMillis()
        RingState.activeAlarmId.value = id
        acquireWakeLock()

        scope.launch {
            val alarm = withContext(Dispatchers.IO) { container.repository.getAlarm(id) }
            startSound(alarm)
            launchRingScreen()
            startNagLoop()
            startFailsafe(alarm)
        }
        return START_STICKY
    }

    private fun startInForeground(notification: Notification) {
        try {
            ServiceCompat.startForeground(
                this, Notifier.NOTIF_RING, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } catch (e: Exception) {
            Log.e(TAG, "startForeground falhou", e)
        }
    }

    private fun startSound(alarm: AlarmEntity?) {
        val player = AlarmSoundPlayer(this)
        sound = player
        player.start(
            toneSpec = alarm?.tone ?: ToneCatalog.DEFAULT,
            intensity = AlarmIntensity.fromName(alarm?.intensity ?: AlarmIntensity.MEDIUM.name),
            vibrate = alarm?.vibrate ?: true,
        )
    }

    /** Abre a tela dos exercícios. Sem a permissão "exibir sobre outros apps", o Android só mostra a notificação. */
    private fun launchRingScreen() {
        val intent = Notifier.ringIntent(this, currentAlarmId)
        if (Settings.canDrawOverlays(this)) {
            try { startActivity(intent) } catch (e: Exception) { Log.w(TAG, "startActivity bloqueado", e) }
        }
    }

    /** Se o usuário sair da tela do alarme, ela é reaberta/renotificada a cada poucos segundos. */
    private fun startNagLoop() {
        nagJob?.cancel()
        nagJob = scope.launch {
            while (isActive) {
                delay(NAG_INTERVAL_MS)
                if (!RingState.activityVisible && currentAlarmId >= 0) {
                    launchRingScreen()
                    getSystemService(NotificationManager::class.java)
                        .notify(Notifier.NOTIF_RING, Notifier.ringNotification(this@AlarmService, currentAlarmId))
                }
            }
        }
    }

    /** Segurança: depois de 60 min o alarme é silenciado e registrado como não concluído. */
    private fun startFailsafe(alarm: AlarmEntity?) {
        failsafeJob?.cancel()
        failsafeJob = scope.launch {
            val prefs = applicationContext.appContainer.ringPrefs
            val elapsed = System.currentTimeMillis() - prefs.ringStartedAt
            delay((MAX_RING_MS - elapsed).coerceAtLeast(0L))
            val startedAt = prefs.ringStartedAt
            withContext(Dispatchers.IO) {
                applicationContext.appContainer.repository.saveSession(
                    startedAt = startedAt,
                    durationMs = MAX_RING_MS,
                    alarmId = alarm?.id,
                    mode = SessionMode.ALARM,
                    completed = false,
                    usedFallback = false,
                    steps = emptyList(),
                )
            }
            stop(applicationContext)
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FitAlarm:ring").apply {
            setReferenceCounted(false)
            acquire(MAX_RING_MS + 60_000L)
        }
    }

    override fun onDestroy() {
        nagJob?.cancel()
        failsafeJob?.cancel()
        scope.cancel()
        sound?.stop()
        sound = null
        try { wakeLock?.takeIf { it.isHeld }?.release() } catch (ignored: Exception) { }
        wakeLock = null
        currentAlarmId = -1
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AlarmService"
        private const val NAG_INTERVAL_MS = 12_000L
        const val MAX_RING_MS = 60 * 60 * 1000L

        fun start(context: Context, alarmId: Int) {
            val app = context.applicationContext
            // Marca antes de subir o serviço: a tela de exercícios confere este valor ao abrir.
            app.appContainer.ringPrefs.activeAlarmId = alarmId
            app.appContainer.ringPrefs.ringStartedAt = System.currentTimeMillis()
            val intent = Intent(app, AlarmService::class.java)
                .putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            try {
                ContextCompat.startForegroundService(app, intent)
            } catch (e: Exception) {
                Log.e(TAG, "Não foi possível iniciar o serviço do alarme", e)
                app.appContainer.ringPrefs.clear()
            }
        }

        /** Encerra o alarme. Só deve ser chamado depois que o desafio foi validado. */
        fun stop(context: Context) {
            val app = context.applicationContext
            app.appContainer.ringPrefs.clear()
            RingState.activeAlarmId.value = null
            app.stopService(Intent(app, AlarmService::class.java))
        }
    }
}
