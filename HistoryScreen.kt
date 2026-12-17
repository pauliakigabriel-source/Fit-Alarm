package com.fitalarm.app.ui.history

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitalarm.app.appContainer
import com.fitalarm.app.data.ExerciseLogEntity
import com.fitalarm.app.data.WorkoutSessionEntity
import com.fitalarm.app.domain.Challenge
import com.fitalarm.app.domain.Days
import com.fitalarm.app.domain.Exercise
import com.fitalarm.app.domain.SessionMode
import com.fitalarm.app.ui.components.FitCard
import com.fitalarm.app.ui.components.FitTopBar
import com.fitalarm.app.ui.components.ScreenFrame
import com.fitalarm.app.ui.components.SectionLabel
import com.fitalarm.app.ui.theme.Fit
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DayBar(val date: LocalDate, val reps: Int)

data class StatsSummary(
    val completedSessions: Int = 0,
    val streakDays: Int = 0,
    val totalReps: Int = 0,
    val totalPlankSeconds: Int = 0,
    /** Repetições por exercício (segundos, no caso da prancha). */
    val perExercise: Map<Exercise, Int> = emptyMap(),
    val week: List<DayBar> = emptyList(),
)

object StatsCalculator {
    fun compute(
        sessions: List<WorkoutSessionEntity>,
        logs: List<ExerciseLogEntity>,
        today: LocalDate,
        zone: ZoneId,
    ): StatsSummary {
        fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

        val alarmDays = sessions
            .filter { it.completed && it.mode == SessionMode.ALARM }
            .map { day(it.startedAt) }
            .toSet()
        var streak = 0
        var cursor = if (today in alarmDays) today else today.minusDays(1)
        while (cursor in alarmDays) {
            streak++
            cursor = cursor.minusDays(1)
        }

        val perExercise = HashMap<Exercise, Int>()
        for (log in logs) {
            val exercise = Exercise.fromName(log.exercise) ?: continue
            val amount = if (exercise.isHold) log.seconds else log.reps
            perExercise[exercise] = (perExercise[exercise] ?: 0) + amount
        }

        // Gráfico: prancha entra como repetições equivalentes (3 s = 1).
        val week = (6 downTo 0).map { back ->
            val date = today.minusDays(back.toLong())
            val reps = logs.filter { day(it.timestamp) == date }
                .sumOf { it.reps + it.seconds / Challenge.PLANK_SECONDS_PER_REP }
            DayBar(date, reps)
        }
        return StatsSummary(
            completedSessions = sessions.count { it.completed },
            streakDays = streak,
            totalReps = logs.sumOf { it.reps },
            totalPlankSeconds = logs.sumOf { it.seconds },
            perExercise = perExercise,
            week = week,
        )
    }
}

data class HistoryState(
    val sessions: List<WorkoutSessionEntity> = emptyList(),
    val stats: StatsSummary = StatsSummary(),
)

class HistoryViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = app.appContainer.repository

    val state: StateFlow<HistoryState> = combine(repo.sessions, repo.logs) { sessions, logs ->
        HistoryState(sessions, StatsCalculator.compute(sessions, logs, LocalDate.now(), ZoneId.systemDefault()))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryState())
}

/** Tela 9: histórico de exercícios e estatísticas. */
@Composable
fun HistoryScreen(onBack: () -> Unit, vm: HistoryViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val stats = state.stats

    ScreenFrame {
        FitTopBar("Histórico", onBack)
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Sequência", "${stats.streakDays}", if (stats.streakDays == 1) "dia" else "dias", Modifier.weight(1f))
                    StatTile("Treinos", "${stats.completedSessions}", "concluídos", Modifier.weight(1f))
                    StatTile("Repetições", "${stats.totalReps}", "no total", Modifier.weight(1f))
                }
            }
            item {
                FitCard(Modifier.fillMaxWidth()) {
                    Text("Últimos 7 dias", style = MaterialTheme.typography.titleSmall, color = Fit.Text)
                    Text(
                        "Repetições por dia (prancha: 3 s = 1 repetição)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Fit.Muted,
                    )
                    WeekChart(stats.week)
                }
            }
            if (stats.perExercise.isNotEmpty()) {
                item { SectionLabel("Por exercício") }
                item {
                    FitCard(Modifier.fillMaxWidth()) {
                        Exercise.entries.filter { it in stats.perExercise }.forEach { e ->
                            val value = stats.perExercise.getValue(e)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                            ) {
                                Text(e.title, style = MaterialTheme.typography.bodyLarge, color = Fit.Text, modifier = Modifier.weight(1f))
                                Text(
                                    if (e.isHold) "$value s" else "$value rep",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Fit.Neon,
                                )
                            }
                        }
                    }
                }
            }
            item { SectionLabel("Sessões recentes") }
            if (state.sessions.isEmpty()) {
                item {
                    Text(
                        "Nada por aqui ainda. Seu primeiro treino de alarme (ou de teste) aparece nesta lista.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Fit.Muted,
                    )
                }
            } else {
                items(state.sessions.take(60), key = { it.id }) { SessionRow(it) }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, unit: String, modifier: Modifier) {
    FitCard(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Fit.Muted)
        Text(value, style = MaterialTheme.typography.displaySmall, color = Fit.Neon)
        Text(unit, style = MaterialTheme.typography.bodySmall, color = Fit.Muted)
    }
}

@Composable
private fun WeekChart(week: List<DayBar>) {
    val max = (week.maxOfOrNull { it.reps } ?: 0).coerceAtLeast(1)
    Row(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        week.forEachIndexed { index, bar ->
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Text("${bar.reps}", style = MaterialTheme.typography.labelSmall, color = Fit.Muted)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((90.dp * bar.reps / max).coerceAtLeast(4.dp))
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (index == week.lastIndex) Fit.Neon else Fit.NeonDim),
                )
                Text(
                    Days.initials[bar.date.dayOfWeek.value - 1],
                    style = MaterialTheme.typography.labelMedium,
                    color = Fit.Muted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SessionRow(session: WorkoutSessionEntity) {
    val ptBr = Locale("pt", "BR")
    val whenText = Instant.ofEpochMilli(session.startedAt).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("EEE, d MMM 'às' HH:mm", ptBr))
    val title = when {
        session.mode == SessionMode.PRACTICE -> "Treino de teste"
        session.completed -> "Alarme concluído"
        else -> "Alarme não concluído"
    }
    val summary = when {
        session.summary == "MATH" -> "Desafio alternativo (matemática)"
        session.summary == "NONE" || session.summary.isBlank() -> "Sem exercícios registrados"
        else -> Challenge.describe(Challenge.decode(session.summary))
    }
    val seconds = session.durationMs / 1000
    val duration = if (seconds >= 60) "${seconds / 60} min ${seconds % 60} s" else "$seconds s"
    FitCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = if (session.completed) Fit.Text else Fit.Warn)
                Text(whenText, style = MaterialTheme.typography.bodySmall, color = Fit.Muted)
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = Fit.Text, modifier = Modifier.padding(top = 4.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(duration, style = MaterialTheme.typography.labelLarge, color = Fit.Neon)
                if (session.usedFallback) Text("alternativa", style = MaterialTheme.typography.labelSmall, color = Fit.Warn)
            }
        }
    }
}
