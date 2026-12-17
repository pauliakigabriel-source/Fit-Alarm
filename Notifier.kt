package com.fitalarm.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.fitalarm.app.R
import com.fitalarm.app.ui.ring.RingActivity

object Notifier {
    const val CHANNEL_RING = "fitalarm_ring"
    const val NOTIF_RING = 1001

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_RING,
            context.getString(R.string.channel_ring_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_ring_desc)
            setSound(null, null) // o som é tocado pelo AlarmSoundPlayer (stream de alarme)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    fun ringIntent(context: Context, alarmId: Int): Intent =
        Intent(context, RingActivity::class.java)
            .putExtra(RingActivity.EXTRA_ALARM_ID, alarmId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** Notificação contínua, sem botão de parar: só os exercícios encerram o alarme. */
    fun ringNotification(context: Context, alarmId: Int): Notification {
        val pending = PendingIntent.getActivity(
            context, alarmId, ringIntent(context, alarmId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_RING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("HORA DE ACORDAR!")
            .setContentText("Seu treino começa agora! Toque para abrir a câmera.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(false)
            .setColor(0xFF39FF6A.toInt())
            .setFullScreenIntent(pending, true)
            .setContentIntent(pending)
            .build()
    }
}
