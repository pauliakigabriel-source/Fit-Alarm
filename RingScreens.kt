package com.fitalarm.app.ui.ring

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitalarm.app.pose.CameraProblem
import com.fitalarm.app.pose.Feedback
import com.fitalarm.app.pose.WorkoutEngine
import com.fitalarm.app.ui.components.GhostButton
import com.fitalarm.app.ui.components.NeonButton
import com.fitalarm.app.ui.components.RoundIconButton
import com.fitalarm.app.ui.components.ScreenFrame
import com.fitalarm.app.ui.home.rememberNow
import com.fitalarm.app.ui.theme.Fit
import com.fitalarm.app.util.requestOrOpenSettings
import java.util.Locale

private val PT_BR = Locale("pt", "BR")

private fun cameraGranted(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
fun RingRoot(vm: WorkoutViewModel, onClose: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()

    // Sem voltar: o alarme só termina com o desafio. (Treino de teste e tela final podem sair.)
    BackHandler(enabled = true) {
        if (ui.practice || ui.stage == Stage.DONE) onClose()
    }
    LaunchedEffect(ui.stage) { if (ui.stage == Stage.CLOSED) onClose() }

    when (ui.stage) {
        Stage.LOADING, Stage.CLOSED -> Box(
            Modifier
                .fillMaxSize()
                .background(Fit.Bg),
        )
        Stage.WAKE -> WakeScreen(ui, vm::onOpenCamera)
        Stage.WORKOUT -> WorkoutScreen(vm, ui, onClose)
        Stage.MATH -> MathScreen(ui, vm::submitMath, vm::backToCamera)
        Stage.VALIDATING -> ValidatingScreen()
        Stage.DONE -> DoneScreen(ui, vm::onFinishClicked)
    }
}

// ---------------------------------------------------------------------------------------------
// Tela 5: alarme ativado
// ---------------------------------------------------------------------------------------------

@Composable
fun WakeScreen(ui: RingUiState, onOpenCamera: () -> Unit) {
    val now = rememberNow()
    val transition = rememberInfiniteTransition(label = "pulse")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "t",
    )

    ScreenFrame {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height * 0.30f)
                val maxR = size.minDimension * 0.62f
                for (k in 0..1) {
                    val p = (t + k * 0.5f) % 1f
                    drawCircle(
                        Fit.Neon.copy(alpha = (1f - p) * 0.40f),
                        radius = maxR * p,
                        center = center,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                }
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    "%02d:%02d".format(now.hour, now.minute),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 112.sp, lineHeight = 112.sp),
                    color = Fit.Text,
                )
                Spacer(Modifier.height(20.dp))
                Text(
                    "HORA DE ACORDAR!",
                    style = MaterialTheme.typography.displayMedium,
                    color = Fit.Neon,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "SEU TREINO COMEÇA AGORA!",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Fit.Text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (ui.label.isNotBlank()) {
                    Text(ui.label, style = MaterialTheme.typography.titleMedium, color = Fit.Muted, modifier = Modifier.padding(top = 8.dp))
                }
                Spacer(Modifier.height(28.dp))
                ui.plan.forEach { step ->
                    Text(
                        step.label.replaceFirstChar { it.titlecase(PT_BR) },
                        style = MaterialTheme.typography.titleMedium,
                        color = Fit.Text,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
                Text(
                    "O alarme só para depois dos exercícios.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Fit.Muted,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        }
        NeonButton(
            "ABRIR CÂMERA",
            onClick = onOpenCamera,
            icon = Icons.Filled.Videocam,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Telas 6 e 7: reconhecimento corporal + execução com contador
// ---------------------------------------------------------------------------------------------

@Composable
fun WorkoutScreen(vm: WorkoutViewModel, ui: RingUiState, onClose: () -> Unit) {
    val context = LocalContext.current
    var hasCamera by remember { mutableStateOf(cameraGranted(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCamera = granted
        if (!granted) vm.onCameraProblem(CameraProblem.NO_PERMISSION)
    }
    LaunchedEffect(Unit) { if (!hasCamera) launcher.launch(Manifest.permission.CAMERA) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { hasCamera = cameraGranted(context) }

    if (!hasCamera) {
        PermissionPanel(
            ui = ui,
            onGrant = { context.requestOrOpenSettings(Manifest.permission.CAMERA) { launcher.launch(it) } },
            onFallback = vm::startFallback,
            onClose = onClose,
        )
        return
    }

    val s = ui.workout
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        CameraPoseView(
            modifier = Modifier.fillMaxSize(),
            onFrame = vm::onPoseFrame,
            onStarted = vm::onCameraStarted,
            onProblem = vm::onCameraProblem,
        )
        PoseOverlay(vm.overlay, Modifier.fillMaxSize())

        // Gradientes para dar leitura ao texto sobre a imagem.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(210.dp)
                .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))),
        )
        if (landscape) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(320.dp)
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xE6000000)))),
            )
        } else {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)))),
            )
        }

        TopHud(ui, s, onClose, Modifier.align(Alignment.TopStart))

        CounterHud(
            ui = ui,
            s = s,
            onFallback = vm::startFallback,
            modifier = if (landscape) {
                Modifier
                    .align(Alignment.CenterEnd)
                    .width(300.dp)
            } else {
                Modifier.align(Alignment.BottomCenter)
            },
        )

        if (s.active && !s.exercise.isHold && s.state == WorkoutEngine.State.RUNNING) {
            DepthGauge(s.movement, Modifier.align(Alignment.CenterStart))
        }

        if (s.state != WorkoutEngine.State.RUNNING) StepDoneOverlay(ui, s)
    }
}

@Composable
private fun TopHud(ui: RingUiState, s: WorkoutEngine.Snapshot, onClose: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (ui.practice) "TREINO DE TESTE" else "ACORDE E SE MOVIMENTE!",
                style = MaterialTheme.typography.labelLarge,
                letterSpacing = 1.5.sp,
                color = Fit.Neon,
                modifier = Modifier.weight(1f),
            )
            if (ui.practice) {
                RoundIconButton(Icons.Filled.Close, "Sair do teste", onClose, background = Color(0x66000000))
            }
        }
        Text(
            s.exercise.title.uppercase(PT_BR),
            style = MaterialTheme.typography.headlineLarge,
            color = Fit.Text,
        )
        Text(
            "Exercício ${s.stepIndex + 1} de ${s.stepCount}",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFCCD6D0),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(s.stepCount) { i ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            when {
                                i < s.stepIndex -> Fit.Neon
                                i == s.stepIndex -> Fit.NeonDim
                                else -> Color(0x55FFFFFF)
                            },
                        ),
                )
            }
        }
    }
}

private fun hudMessage(s: WorkoutEngine.Snapshot): Pair<String, Boolean> {
    if (!s.personVisible) return Feedback.NO_PERSON.text to true
    if (s.feedback != Feedback.NONE) return s.feedback.text to s.feedback.isCorrection
    if (!s.active) return s.exercise.setupTip to false
    val remaining = (s.target - s.progress).coerceAtLeast(0)
    return if (s.exercise.isHold) {
        "Segure! Faltam $remaining s." to false
    } else {
        "Continue! Faltam $remaining ${if (remaining == 1) "repetição" else "repetições"}!" to false
    }
}

@Composable
private fun CounterHud(ui: RingUiState, s: WorkoutEngine.Snapshot, onFallback: () -> Unit, modifier: Modifier) {
    val (message, isFix) = hudMessage(s)
    val pop = remember { Animatable(1f) }
    LaunchedEffect(s.progress) {
        if (s.progress > 0) {
            pop.snapTo(1.16f)
            pop.animateTo(1f, spring(dampingRatio = 0.45f))
        }
    }

    Column(
        modifier
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        if (!s.active && s.state == WorkoutEngine.State.RUNNING) {
            Row(
                Modifier.padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusChip("Pessoa", s.personVisible)
                StatusChip("Corpo inteiro", s.personVisible && s.bodyVisible)
                StatusChip("Posição", false)
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                "${s.progress}",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 128.sp,
                    lineHeight = 120.sp,
                    shadow = Shadow(Fit.Neon.copy(alpha = 0.55f), Offset.Zero, 32f),
                ),
                color = Fit.Neon,
                modifier = Modifier.graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                },
            )
            Text(
                if (s.exercise.isHold) " / ${s.target} s" else " / ${s.target}",
                style = MaterialTheme.typography.displaySmall,
                color = Fit.Text,
                modifier = Modifier.padding(bottom = 18.dp),
            )
        }
        ProgressBar((s.progress.toFloat() / s.target.coerceAtLeast(1)).coerceIn(0f, 1f))
        Text(
            message,
            style = MaterialTheme.typography.titleMedium,
            color = if (isFix) Fit.Warn else Fit.Text,
            modifier = Modifier.padding(top = 12.dp),
        )
        if (ui.fallbackOffered && ui.allowFallback) {
            Column(Modifier.padding(top = 14.dp)) {
                Text(problemText(ui.problem), style = MaterialTheme.typography.bodySmall, color = Fit.Warn)
                GhostButton("Usar desafio alternativo", onFallback, Modifier.padding(top = 6.dp))
            }
        }
    }
}

private fun problemText(problem: CameraProblem?): String = when (problem) {
    CameraProblem.NO_PERMISSION -> "Sem permissão de câmera."
    CameraProblem.NO_CAMERA -> "Não encontrei uma câmera neste aparelho."
    CameraProblem.CAMERA_ERROR -> "A câmera não abriu."
    CameraProblem.MODEL_MISSING -> "O reconhecimento corporal não está disponível."
    CameraProblem.NO_FRAMES -> "A câmera parou de enviar imagens."
    CameraProblem.NOT_DETECTED -> "Não consegui reconhecer sua posição."
    null -> "Problemas com a câmera?"
}

@Composable
private fun StatusChip(text: String, ok: Boolean) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (ok) Fit.NeonDeep else Color(0x99000000))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(if (ok) Fit.Neon else Color(0x66FFFFFF)),
            contentAlignment = Alignment.Center,
        ) {
            if (ok) Icon(Icons.Filled.Check, null, tint = Fit.OnNeon, modifier = Modifier.size(10.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (ok) Fit.Neon else Fit.Text,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

@Composable
private fun ProgressBar(fraction: Float) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Color(0x55FFFFFF)),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction)
                .clip(RoundedCornerShape(5.dp))
                .background(Fit.Neon),
        )
    }
}

/** Barra vertical que mostra a profundidade do movimento em tempo real. */
@Composable
private fun DepthGauge(movement: Float, modifier: Modifier) {
    Box(
        modifier
            .padding(start = 10.dp)
            .width(12.dp)
            .height(170.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0x55FFFFFF)),
    ) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(movement.coerceIn(0.03f, 1f))
                .clip(RoundedCornerShape(6.dp))
                .background(Fit.Neon),
        )
    }
}

@Composable
private fun StepDoneOverlay(ui: RingUiState, s: WorkoutEngine.Snapshot) {
    val next = ui.plan.getOrNull(s.stepIndex + 1)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xE60C0F0D)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Box(
                Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(Fit.Neon),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Check, null, tint = Fit.OnNeon, modifier = Modifier.size(52.dp)) }
            Text(
                "${s.exercise.title.uppercase(PT_BR)} CONCLUÍDO!",
                style = MaterialTheme.typography.displaySmall,
                color = Fit.Neon,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 20.dp),
            )
            Text(
                if (next != null) "Próximo: ${next.exercise.title}" else "Validando seu treino…",
                style = MaterialTheme.typography.titleMedium,
                color = Fit.Text,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun PermissionPanel(ui: RingUiState, onGrant: () -> Unit, onFallback: () -> Unit, onClose: () -> Unit) {
    ScreenFrame {
        Column(
            Modifier
                .weight(1f)
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.Videocam, null, tint = Fit.Neon, modifier = Modifier.size(56.dp))
            Text(
                "Preciso da câmera para contar seus exercícios",
                style = MaterialTheme.typography.headlineMedium,
                color = Fit.Text,
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                "As imagens são analisadas só no aparelho. Nada é gravado, salvo ou enviado.",
                style = MaterialTheme.typography.bodyLarge,
                color = Fit.Muted,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Column(
            Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NeonButton("Permitir câmera", onGrant, Modifier.fillMaxWidth())
            if (ui.practice) {
                GhostButton("Sair", onClose, Modifier.fillMaxWidth())
            } else if (ui.allowFallback) {
                GhostButton("Usar desafio alternativo", onFallback, Modifier.fillMaxWidth())
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Alternativa segura: contas de matemática
// ---------------------------------------------------------------------------------------------

@Composable
fun MathScreen(ui: RingUiState, onSubmit: (String) -> Unit, onBackToCamera: () -> Unit) {
    val math = ui.math ?: return
    var text by remember(math.problem) { mutableStateOf("") }

    ScreenFrame(Modifier.imePadding()) {
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text("DESAFIO ALTERNATIVO", style = MaterialTheme.typography.labelLarge, letterSpacing = 1.5.sp, color = Fit.Warn)
            Text(
                "Resolva ${math.needed} contas para desligar o alarme.",
                style = MaterialTheme.typography.titleMedium,
                color = Fit.Muted,
                modifier = Modifier.padding(top = 4.dp),
            )
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(math.needed) { i ->
                    Box(
                        Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(if (i < math.solved) Fit.Neon else Fit.SurfaceHigh),
                    )
                }
            }
            Text(
                math.problem,
                style = MaterialTheme.typography.displayMedium,
                color = Fit.Text,
                modifier = Modifier.padding(top = 32.dp),
            )
            if (math.lastWrong) {
                Text("Resposta errada. Aqui vai outra conta.", style = MaterialTheme.typography.bodyMedium, color = Fit.Danger)
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter { c -> c.isDigit() }.take(6) },
                singleLine = true,
                label = { Text("Sua resposta") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSubmit(text) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp),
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
        }
        Column(
            Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NeonButton("Confirmar", { onSubmit(text) }, Modifier.fillMaxWidth(), enabled = text.isNotEmpty())
            GhostButton("Tentar a câmera de novo", onBackToCamera, Modifier.fillMaxWidth())
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Validação e conclusão (tela 8)
// ---------------------------------------------------------------------------------------------

@Composable
fun ValidatingScreen() {
    ScreenFrame {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator(color = Fit.Neon)
            Text(
                "Validando seu treino…",
                style = MaterialTheme.typography.headlineSmall,
                color = Fit.Text,
                modifier = Modifier.padding(top = 20.dp),
            )
        }
    }
}

@Composable
fun DoneScreen(ui: RingUiState, onFinish: () -> Unit) {
    val c = ui.completion
    ScreenFrame {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(Fit.Neon),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Bolt, null, tint = Fit.OnNeon, modifier = Modifier.size(56.dp)) }
            Text(
                "TREINO CONCLUÍDO!",
                style = MaterialTheme.typography.displayMedium,
                color = Fit.Neon,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 24.dp),
            )
            if (c != null) {
                Text(
                    c.message,
                    style = MaterialTheme.typography.titleMedium,
                    color = Fit.Text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp),
                )
                val seconds = c.durationMs / 1000
                val time = if (seconds >= 60) "${seconds / 60} min ${seconds % 60} s" else "$seconds s"
                Row(Modifier.padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Stat("Tempo", time)
                    if (c.totalReps > 0) Stat("Repetições", "${c.totalReps}")
                    if (c.plankSeconds > 0) Stat("Prancha", "${c.plankSeconds} s")
                }
            }
            if (!ui.practice) {
                Text(
                    "Alarme desligado. Bom dia!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Fit.Muted,
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
        }
        NeonButton(
            if (ui.practice) "VOLTAR" else "COMEÇAR O DIA",
            onClick = onFinish,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
        )
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = Fit.Text, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = Fit.Muted)
    }
}
