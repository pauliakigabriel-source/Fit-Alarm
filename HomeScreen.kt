package com.fitalarm.app.ui.home

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitalarm.app.data.AlarmEntity
import com.fitalarm.app.domain.AlarmTime
import com.fitalarm.app.domain.Challenge
import com.fitalarm.app.domain.Days
import com.fitalarm.app.domain.Exercise
import com.fitalarm.app.ui.components.FitCard
import com.fitalarm.app.ui.components.FitSwitch
import com.fitalarm.app.ui.components.RoundIconButton
import com.fitalarm.app.ui.components.SectionLabel
import com.fitalarm.app.ui.ring.RingActivity
import com.fitalarm.app.ui.theme.Fit
import com.fitalarm.app.util.readReliability
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun rememberNow(): ZonedDateTime {
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            delay(1000L - System.currentTimeMillis() % 1000L)
        }
    }
    return now
}

@Composable
fun HomeScreen(
    onNewAlarm: () -> Unit,
    onEdit: (AlarmEntity) -> Unit,
    onHistory: () -> Unit,
    onHealth: () -> Unit,
    vm: HomeViewModel = viewModel(),
) {
    val alarms by vm.alarms.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val now = rememberNow()
    var status by remember { mutableStateOf(readReliability(context)) }
    var showPractice by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { status = readReliability(context) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { status = readReliability(context) }

    // Pede câmera e notificações uma única vez, na primeira abertura.
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("fitalarm_ui", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("asked_initial_permissions", false)) {
            prefs.edit().putBoolean("asked_initial_permissions", true).apply()
            val needed = buildList {
                if (!status.camera) add(Manifest.permission.CAMERA)
                if (Build.VERSION.SDK_INT >= 33 && !status.notifications) add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (needed.isNotEmpty()) permissionLauncher.launch(needed.toTypedArray())
        }
    }

    val minuteKey = now.truncatedTo(ChronoUnit.MINUTES)
    val next = remember(alarms, minuteKey) {
        alarms.filter { it.enabled }
            .mapNotNull { a -> AlarmTime.nextTrigger(a.hour, a.minute, a.daysMask, now)?.let { a to it } }
            .minByOrNull { it.second }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Fit.Bg),
    ) {
        LazyColumn(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                TopRow(
                    healthBadge = status.pendingCritical > 0,
                    onPractice = { showPractice = true },
                    onHistory = onHistory,
                    onHealth = onHealth,
                )
            }
            item { ClockBlock(now) }
            if (status.pendingCritical > 0) {
                item {
                    FitCard(onClick = onHealth) {
                        Text(
                            "${status.pendingCritical} ajuste(s) pendente(s)",
                            style = MaterialTheme.typography.titleMedium,
                            color = Fit.Warn,
                        )
                        Text(
                            "Sem eles o alarme pode não tocar ou não abrir a câmera. Toque para corrigir.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Fit.Muted,
                        )
                    }
                }
            }
            item { NextAlarmCard(next?.first, next?.second, now) }
            item { SectionLabel("Seus alarmes") }
            if (alarms.isEmpty()) {
                item {
                    Text(
                        "Nenhum alarme ainda. Crie o primeiro e escolha os exercícios que vão te tirar da cama.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Fit.Muted,
                    )
                }
            } else {
                items(alarms, key = { it.id }) { alarm ->
                    AlarmRow(alarm, onClick = { onEdit(alarm) }, onToggle = { vm.setEnabled(alarm.id, it) })
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = onNewAlarm,
            containerColor = Fit.Neon,
            contentColor = Fit.OnNeon,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(20.dp),
        ) {
            Icon(Icons.Filled.Add, null)
            Spacer(Modifier.size(8.dp))
            Text("Novo alarme", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }

    if (showPractice) {
        AlertDialog(
            onDismissRequest = { showPractice = false },
            title = { Text("Testar um exercício") },
            text = {
                Column {
                    Text(
                        "Treine com a câmera sem tocar o alarme. Ótimo para achar o melhor lugar para o celular.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Fit.Muted,
                    )
                    Spacer(Modifier.size(8.dp))
                    Exercise.entries.forEach { e ->
                        TextButton(
                            onClick = {
                                showPractice = false
                                RingActivity.startPractice(context, e)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(e.title, color = Fit.Neon, style = MaterialTheme.typography.titleMedium) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showPractice = false }) { Text("Fechar", color = Fit.Muted) } },
        )
    }
}

@Composable
private fun TopRow(healthBadge: Boolean, onPractice: () -> Unit, onHistory: () -> Unit, onHealth: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Bolt, null, tint = Fit.Neon)
        Text(
            "FIT ALARM",
            style = MaterialTheme.typography.headlineSmall,
            color = Fit.Neon,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
        )
        RoundIconButton(Icons.Filled.FitnessCenter, "Testar exercícios", onPractice)
        Spacer(Modifier.size(8.dp))
        RoundIconButton(Icons.Filled.History, "Histórico", onHistory)
        Spacer(Modifier.size(8.dp))
        Box {
            RoundIconButton(Icons.Filled.HealthAndSafety, "Saúde do alarme", onHealth)
            if (healthBadge) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(12.dp)
                        .background(Fit.Danger, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun ClockBlock(now: ZonedDateTime) {
    val ptBr = Locale("pt", "BR")
    val date = now.format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", ptBr))
        .replaceFirstChar { it.titlecase(ptBr) }
    Column(Modifier.padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                "%02d:%02d".format(now.hour, now.minute),
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 116.sp, lineHeight = 116.sp),
                color = Fit.Text,
            )
            Text(
                ":%02d".format(now.second),
                style = MaterialTheme.typography.displaySmall,
                color = Fit.Neon,
                modifier = Modifier.padding(start = 6.dp, bottom = 14.dp),
            )
        }
        Text(date, style = MaterialTheme.typography.titleMedium, color = Fit.Muted)
        Text(
            "Não basta acordar. Você precisa se movimentar!",
            style = MaterialTheme.typography.bodyMedium,
            color = Fit.NeonDim,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun NextAlarmCard(alarm: AlarmEntity?, at: ZonedDateTime?, now: ZonedDateTime) {
    FitCard(accent = alarm != null, modifier = Modifier.fillMaxWidth()) {
        if (alarm == null || at == null) {
            Text("Nenhum alarme ativo", style = MaterialTheme.typography.titleMedium, color = Fit.Text)
            Text(
                "Ative ou crie um alarme para começar o dia em movimento.",
                style = MaterialTheme.typography.bodyMedium,
                color = Fit.Muted,
            )
        } else {
            Text("Próximo alarme", style = MaterialTheme.typography.labelLarge, color = Fit.Muted)
            Text(
                "${AlarmTime.dayWord(now, at)}, ${AlarmTime.clock(alarm.hour, alarm.minute)}",
                style = MaterialTheme.typography.headlineMedium,
                color = Fit.Neon,
            )
            Text(AlarmTime.relative(now, at), style = MaterialTheme.typography.bodyLarge, color = Fit.Text)
            Text(
                Challenge.describe(alarm.steps()),
                style = MaterialTheme.typography.bodyMedium,
                color = Fit.Muted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun AlarmRow(alarm: AlarmEntity, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    val on = alarm.enabled
    FitCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    AlarmTime.clock(alarm.hour, alarm.minute),
                    style = MaterialTheme.typography.displaySmall,
                    color = if (on) Fit.Text else Fit.Muted,
                )
                val subtitle = Days.describe(alarm.daysMask) +
                    if (alarm.label.isNotBlank()) ", ${alarm.label}" else ""
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Fit.Muted)
                Text(
                    Challenge.describe(alarm.steps()),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (on) Fit.NeonDim else Fit.Muted,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            FitSwitch(checked = on, onChecked = onToggle)
        }
    }
}
