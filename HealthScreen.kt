package com.fitalarm.app.ui.health

import android.Manifest
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.fitalarm.app.ui.components.FitCard
import com.fitalarm.app.ui.components.FitTopBar
import com.fitalarm.app.ui.components.GhostButton
import com.fitalarm.app.ui.components.ScreenFrame
import com.fitalarm.app.ui.theme.Fit
import com.fitalarm.app.util.openNotificationSettings
import com.fitalarm.app.util.openSystemSettings
import com.fitalarm.app.util.readReliability
import com.fitalarm.app.util.requestOrOpenSettings

@Composable
fun HealthScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(readReliability(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { status = readReliability(context) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        status = readReliability(context)
    }

    ScreenFrame {
        FitTopBar("Saúde do alarme", onBack)
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "O Android tem várias travas que podem atrasar ou silenciar um alarme. " +
                    "Deixe tudo abaixo em dia para ele tocar com segurança.",
                style = MaterialTheme.typography.bodyMedium,
                color = Fit.Muted,
            )

            HealthRow(
                title = "Câmera",
                detail = "Conta seus exercícios. As imagens são analisadas no aparelho e nunca são salvas nem enviadas.",
                ok = status.camera,
                actionLabel = "Permitir câmera",
            ) { context.requestOrOpenSettings(Manifest.permission.CAMERA) { permissionLauncher.launch(it) } }

            HealthRow(
                title = "Notificações",
                detail = "Necessárias para o alarme aparecer na tela de bloqueio.",
                ok = status.notifications,
                actionLabel = "Permitir notificações",
            ) {
                if (Build.VERSION.SDK_INT >= 33) {
                    context.requestOrOpenSettings(Manifest.permission.POST_NOTIFICATIONS) { permissionLauncher.launch(it) }
                } else {
                    context.openNotificationSettings()
                }
            }

            if (Build.VERSION.SDK_INT >= 34) {
                HealthRow(
                    title = "Alarme em tela cheia",
                    detail = "Permite abrir a tela do alarme por cima da tela de bloqueio.",
                    ok = status.fullScreenIntent,
                    actionLabel = "Permitir",
                ) { context.openSystemSettings(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT) }
            }

            if (Build.VERSION.SDK_INT >= 31) {
                HealthRow(
                    title = "Alarmes e lembretes exatos",
                    detail = "Garante o disparo no minuto certo, mesmo com o celular em repouso.",
                    ok = status.exactAlarm,
                    actionLabel = "Permitir",
                ) { context.openSystemSettings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM) }
            }

            HealthRow(
                title = "Sem restrição de bateria (recomendado)",
                detail = "Evita que o sistema encerre o app antes do alarme.",
                ok = status.batteryUnrestricted,
                actionLabel = "Remover restrição",
            ) { context.openSystemSettings(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS) }

            HealthRow(
                title = "Exibir sobre outros apps (recomendado)",
                detail = "Reabre a tela do alarme se você tentar sair dela sem terminar os exercícios.",
                ok = status.overlay,
                actionLabel = "Permitir",
            ) { context.openSystemSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION) }

            FitCard {
                Text("Alguns fabricantes são mais agressivos", style = MaterialTheme.typography.titleSmall, color = Fit.Text)
                Text(
                    "Em Xiaomi, Huawei, Oppo, Vivo e algumas versões da Samsung, procure nas configurações do app " +
                        "por \"Início automático\", \"Executar em segundo plano\" ou \"Bateria > Sem restrições\" " +
                        "e ative para o FIT ALARM. Teste o alarme criando um para daqui a 2 minutos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Fit.Muted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.size(24.dp))
        }
    }
}

@Composable
private fun HealthRow(title: String, detail: String, ok: Boolean, actionLabel: String, onAction: () -> Unit) {
    FitCard(accent = false) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                null,
                tint = if (ok) Fit.Neon else Fit.Warn,
                modifier = Modifier.padding(top = 2.dp),
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Fit.Text)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = Fit.Muted)
                if (!ok) {
                    GhostButton(actionLabel, onAction, Modifier.padding(top = 10.dp))
                }
            }
        }
    }
}
