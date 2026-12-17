package com.fitalarm.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitalarm.app.domain.Challenge
import com.fitalarm.app.domain.Difficulty
import com.fitalarm.app.domain.Exercise
import com.fitalarm.app.ui.components.ExercisePictogram
import com.fitalarm.app.ui.components.FitCard
import com.fitalarm.app.ui.components.FitTopBar
import com.fitalarm.app.ui.components.NeonButton
import com.fitalarm.app.ui.components.ScreenFrame
import com.fitalarm.app.ui.components.SectionLabel
import com.fitalarm.app.ui.components.Stepper
import com.fitalarm.app.ui.ring.RingActivity
import com.fitalarm.app.ui.theme.Fit

/** Tela 3: seleção dos exercícios. */
@Composable
fun ExerciseSelectionScreen(vm: EditorViewModel, onBack: () -> Unit) {
    val draft by vm.draft.collectAsStateWithLifecycle()
    val context = LocalContext.current

    ScreenFrame {
        FitTopBar("Exercícios", onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Escolha um ou mais. Eles serão feitos em sequência, e o alarme só para depois do último.",
                style = MaterialTheme.typography.bodyMedium,
                color = Fit.Muted,
            )
            Exercise.entries.forEach { exercise ->
                val selected = exercise in draft.exercises
                FitCard(onClick = { vm.toggleExercise(exercise) }, accent = selected, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ExercisePictogram(exercise, Modifier.size(76.dp))
                        Column(
                            Modifier
                                .weight(1f)
                                .padding(horizontal = 14.dp),
                        ) {
                            Text(exercise.title, style = MaterialTheme.typography.headlineSmall, color = Fit.Text)
                            Text(exercise.summary, style = MaterialTheme.typography.bodySmall, color = Fit.Muted)
                            TextButton(onClick = { RingActivity.startPractice(context, exercise) }) {
                                Text("Testar com a câmera", color = Fit.Neon)
                            }
                        }
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (selected) Fit.Neon else Fit.SurfaceHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) Icon(Icons.Filled.Check, null, tint = Fit.OnNeon)
                        }
                    }
                }
            }
            Spacer(Modifier.size(12.dp))
        }
        NeonButton(
            "Concluir",
            onClick = onBack,
            enabled = draft.exercises.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        )
    }
}

/** Tela 4: configuração da dificuldade. */
@Composable
fun DifficultyScreen(vm: EditorViewModel, onBack: () -> Unit) {
    val draft by vm.draft.collectAsStateWithLifecycle()

    ScreenFrame {
        FitTopBar("Dificuldade", onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Difficulty.entries.forEach { d ->
                val selected = draft.difficulty == d
                FitCard(onClick = { vm.setDifficulty(d) }, accent = selected, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(d.title, style = MaterialTheme.typography.headlineSmall, color = if (selected) Fit.Neon else Fit.Text)
                            Text(describe(d), style = MaterialTheme.typography.bodyMedium, color = Fit.Muted)
                        }
                        if (d != Difficulty.CUSTOM) {
                            Text(
                                "${d.reps}",
                                style = MaterialTheme.typography.displaySmall,
                                color = if (selected) Fit.Neon else Fit.Muted,
                            )
                        }
                    }
                }
            }

            if (draft.difficulty == Difficulty.CUSTOM) {
                SectionLabel("Meta de cada exercício")
                FitCard(Modifier.fillMaxWidth()) {
                    draft.exercises.sortedBy { it.ordinal }.forEach { exercise ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(exercise.title, style = MaterialTheme.typography.titleSmall, color = Fit.Text, modifier = Modifier.weight(1f))
                            Stepper(
                                value = draft.targetOf(exercise),
                                onChange = { vm.setCustomTarget(exercise, it) },
                                range = Challenge.targetRange(exercise),
                                step = Challenge.targetStep(exercise),
                                suffix = if (exercise.isHold) " s" else "",
                            )
                        }
                    }
                }
            }

            SectionLabel("Seu desafio")
            Text(Challenge.describe(draft.steps), style = MaterialTheme.typography.bodyLarge, color = Fit.Text)
            Spacer(Modifier.size(12.dp))
        }
        NeonButton(
            "Concluir",
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        )
    }
}

private fun describe(d: Difficulty): String = when (d) {
    Difficulty.EASY -> "5 repetições por exercício. Prancha: 15 s."
    Difficulty.MEDIUM -> "10 repetições por exercício. Prancha: 30 s."
    Difficulty.HARD -> "20 repetições por exercício. Prancha: 60 s."
    Difficulty.CUSTOM -> "Misture exercícios e defina repetições ou segundos de cada um."
}
