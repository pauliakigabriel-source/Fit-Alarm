package com.fitalarm.app.util

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Fotografia das permissões/ajustes que influenciam a confiabilidade do alarme. */
data class ReliabilityStatus(
    val camera: Boolean,
    val notifications: Boolean,
    val fullScreenIntent: Boolean,
    val exactAlarm: Boolean,
    val batteryUnrestricted: Boolean,
    val overlay: Boolean,
) {
    val pendingCritical: Int
        get() = listOf(camera, notifications, fullScreenIntent, exactAlarm).count { !it }
    val pendingOptional: Int
        get() = listOf(batteryUnrestricted, overlay).count { !it }
}

fun readReliability(context: Context): ReliabilityStatus {
    val camera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    val notifications = NotificationManagerCompat.from(context).areNotificationsEnabled()
    val nm = context.getSystemService(NotificationManager::class.java)
    val fullScreen = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || nm.canUseFullScreenIntent()
    val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    val battery = context.getSystemService(PowerManager::class.java)
        .isIgnoringBatteryOptimizations(context.packageName)
    return ReliabilityStatus(
        camera = camera,
        notifications = notifications,
        fullScreenIntent = fullScreen,
        exactAlarm = exact,
        batteryUnrestricted = battery,
        overlay = Settings.canDrawOverlays(context),
    )
}

fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

fun Context.openNotificationSettings() {
    startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

/** Abre a tela de ajuste do sistema; se o fabricante não tiver essa tela, cai nas configurações do app. */
fun Context.openSystemSettings(action: String, withPackage: Boolean = true) {
    val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (withPackage) intent.data = Uri.parse("package:$packageName")
    try {
        startActivity(intent)
    } catch (e: Exception) {
        openAppSettings()
    }
}

/**
 * Pede a permissão pelo diálogo do sistema; se o Android já não mostra mais o diálogo
 * (negada com "não perguntar novamente"), leva o usuário às configurações do app.
 */
fun Context.requestOrOpenSettings(permission: String, launch: (String) -> Unit) {
    val prefs = getSharedPreferences("fitalarm_ui", Context.MODE_PRIVATE)
    val key = "asked_$permission"
    val activity = findActivity()
    val canRationale = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
    if (prefs.getBoolean(key, false) && !canRationale) {
        openAppSettings()
    } else {
        prefs.edit().putBoolean(key, true).apply()
        launch(permission)
    }
}
