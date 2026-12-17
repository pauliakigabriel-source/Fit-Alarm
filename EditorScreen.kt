package com.fitalarm.app.ui.editor

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitalarm.app.alarm.AlarmService
import com.fitalarm.app.alarm.AlarmSoundPlayer
import com.fitalarm.app.alarm.Notifier
import com.fitalarm.app.domain.AlarmIntensity
import com.fitalarm.app.domain.Challenge
import com.fitalarm.app.domain.Difficulty
import com.fitalarm.app.domain.ToneCatalog
import com.fitalarm.app.ui.components.ChoiceRow
import com.fitalarm.app.ui.components.DayChips
import com.fitalarm.app.ui.components.FitCard
import com.fitalarm.app.ui.components.FitTopBar
import com.fitalarm.app.ui.components.GhostButton
import com.fitalarm.app.ui.components.NeonButton
import com.fitalarm.app.ui.components.ScreenFrame
import com.fitalarm.app.ui.components.SectionLabel
import com.fitalarm.app.ui.components.SwitchRow
import com.fitalarm.app.ui.theme.Fit

fun toneLabel(context: Context, spec: String): String = when {
    spec.startsWith(ToneCatalog.URI_PREFIX) -> runCatching {
        RingtoneManager.getRingtone(context, Uri.parse(spec.removePrefix(ToneCatalog.URI_PREFIX))).getTitle(context)
    }.getOrDefault("Toque do aparelho")
    else -> ToneCatalog.builtin.firstOrNull { it.first == spec }?.second ?: "Despertar clássico"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    vm: EditorViewModel,
    onBack: () -> Unit,
    onPickExercises: () -> Unit,
    onPickDifficulty: () -> Unit,
) {
    val draft by vm.draft.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val timeState = rememberTimePickerState(initialHour = draft.hour, initialMinute = draft.minute, is24Hour = true)
    LaunchedEffect(timeState.hour, timeState.minute) { vm.setTime(timeState.hour, timeState.minute) }

    var showTones by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val toneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val uri = IntentCompat.getParcelableExtra(data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            if (uri != null) vm.setTone(ToneCatalog.URI_PREFIX + uri.toString())
        }
    }

    fun openDevicePicker() {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Escolha o toque do alarme")
            if (draft.tone.startsWith(ToneCatalog.URI_PREFIX)) {
                putExtra(
                    RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                    Uri.parse(draft.tone.removePrefix(ToneCatalog.URI_PREFIX)),
                )
            }
        }
        toneLauncher.launch(intent)
    }

    ScreenFrame(Modifier.imePadding()) {
        FitTopBar(if (draft.id == 0) "Novo alarme" else "Editar alarme", onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(
                    state = timeState,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = Fit.SurfaceHigh,
                        selectorColor = Fit.Neon,
                        clockDialSelectedContentColor = Fit.OnNeon,
                        clockDialUnselectedContentColor = Fit.Text,
                        timeSelectorSelectedContainerColor = Fit.NeonDeep,
                        timeSelectorUnselectedContainerColor = Fit.SurfaceHigh,
                        timeSelectorSelectedContentColor = Fit.Neon,
                        timeSelectorUnselectedContentColor = Fit.Text,
                    ),
                )
            }

            SectionLabel("Repetir")
            DayChips(draft.daysMask, vm::setDays)

            Spacer(Modifier.size(16.dp))
            OutlinedTextField(
                value = draft.label,
                onValueChange = vm::setLabel,
                label = { Text("Nome (opcional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Fit.Text,
                    unfocusedTextColor = Fit.Text,
                    cursorColor = Fit.Neon,
                    focusedBorderColor = Fit.Neon,
                    unfocusedBorderColor = Fit.Line,
                    focusedLabelColor = Fit.Neon,
                    unfocusedLabelColor = Fit.Muted,
                ),
            )

            SectionLabel("Desafio para desligar")
            FitCard {
                NavRow(
                    "Exercícios",
                    if (draft.exercises.isEmpty()) "Escolha pelo menos um"
                    else draft.exercises.sortedBy { it.ordinal }.joinToString(", ") { it.title },
                    onPickExercises,
                )
                Spacer(Modifier.size(12.dp))
                NavRow(
                    "Dificuldade",
                    if (draft.difficulty == Difficulty.CUSTOM) "Personalizado"
                    else "${draft.difficulty.title}: ${draft.difficulty.reps} repetições por exercício",
                    onPickDifficulty,
                )
                Text(
                    "Você fará: " + Challenge.describe(draft.steps),
                    style = MaterialTheme.typography.bodySmall,
                    color = Fit.NeonDim,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            SectionLabel("Som")
            FitCard {
                NavRow("Toque", toneLabel(context, draft.tone)) { showTones = true }
                Spacer(Modifier.size(14.dp))
                Text("Intensidade", style = MaterialTheme.typography.titleSmall, color = Fit.Text)
                Text(
                    "Suave sobe devagar; Forte toca no volume máximo desde o início.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Fit.Muted,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                ChoiceRow(AlarmIntensity.entries, draft.intensity, { it.title }, vm::setIntensity)
                Spacer(Modifier.size(8.dp))
                SwitchRow("Vibrar", null, draft.vibrate, vm::setVibrate)
            }

            SectionLabel("Segurança")
            FitCard {
                SwitchRow(
                    "Alternativa se a câmera falhar",
                    "Se a câmera ou o reconhecimento falharem, permite desligar resolvendo contas de matemática. Se desativar e a câmera falhar, o alarme só para sozinho depois de 60 min.",
                    draft.allowFallback,
                    vm::setAllowFallback,
                )
            }
            Spacer(Modifier.size(24.dp))
        }

        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NeonButton(
                "Salvar alarme",
                onClick = { vm.save { onBack() } },
                enabled = draft.exercises.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            )
            if (draft.id != 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(
                        "Testar agora",
                        onClick = {
                            vm.save { id ->
                                AlarmService.start(context, id)
                                context.startActivity(Notifier.ringIntent(context, id))
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = draft.exercises.isNotEmpty(),
                    )
                    GhostButton("Excluir", onClick = { confirmDelete = true }, modifier = Modifier.weight(1f))
                }
            }
        }
    }

    if (showTones) {
        ToneDialog(
            current = draft.tone,
            onSelect = vm::setTone,
            onPickDevice = { openDevicePicker() },
            onDismiss = { showTones = false },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Excluir alarme?") },
            text = { Text("Essa ação não pode ser desfeita.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete { onBack() }
                }) { Text("Excluir", color = Fit.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar", color = Fit.Muted) } },
        )
    }
}

@Composable
private fun NavRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Fit.Text)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = Fit.Muted)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Fit.Muted)
    }
}

@Composable
private fun ToneDialog(
    current: String,
    onSelect: (String) -> Unit,
    onPickDevice: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val preview = remember { AlarmSoundPlayer(context) }
    DisposableEffect(Unit) { onDispose { preview.stop() } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Toque do alarme") },
        text = {
            Column {
                ToneCatalog.builtin.forEach { (spec, name) ->
                    ToneOption(name, selected = current == spec) {
                        onSelect(spec)
                        preview.start(spec, AlarmIntensity.MEDIUM, vibrate = false, adjustSystemVolume = false)
                    }
                }
                ToneOption("Escolher do aparelho…", selected = current.startsWith(ToneCatalog.URI_PREFIX)) {
                    preview.stop()
                    onPickDevice()
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Pronto", color = Fit.Neon) } },
    )
}

@Composable
private fun ToneOption(name: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) Fit.Neon else Fit.Text,
            modifier = Modifier.weight(1f),
        )
        if (selected) Text("●", color = Fit.Neon)
    }
}
