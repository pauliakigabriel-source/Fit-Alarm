package com.fitalarm.app.ui.ring

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fitalarm.app.alarm.AlarmService
import com.fitalarm.app.appContainer
import com.fitalarm.app.data.AlarmEntity
import com.fitalarm.app.domain.Challenge
import com.fitalarm.app.domain.ChallengeStep
import com.fitalarm.app.domain.Difficulty
import com.fitalarm.app.domain.Exercise
import com.fitalarm.app.domain.SessionMode
import com.fitalarm.app.pose.CameraProblem
import com.fitalarm.app.pose.PoseFrame
import com.fitalarm.app.pose.WorkoutEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

enum class Stage { LOADING, WAKE, WORKOUT, MATH, VALIDATING, DONE, CLOSED }

data class MathState(val problem: String, val solved: Int, val needed: Int, val lastWrong: Boolean = false)

data class Completion(
    val durationMs: Long,
    val totalReps: Int,
    val plankSeconds: Int,
    val usedFallback: Boolean,
    val message: String,
)

data class RingUiState(
    val stage: Stage = Stage.LOADING,
    val practice: Boolean = false,
    val label: String = "",
    val plan: List<ChallengeStep> = emptyList(),
    val workout: WorkoutEngine.Snapshot = WorkoutEngine.Snapshot(),
    val math: MathState? = null,
    val allowFallback: Boolean = true,
    val problem: CameraProblem? = null,
    val fallbackOffered: Boolean = false,
    val completion: Completion? = null,
)

data class OverlayState(val frame: PoseFrame? = null, val ok: Boolean = true)

class WorkoutViewModel(
    app: Application,
    private val alarmId: Int,
    private val practiceSpec: String?,
) : AndroidViewModel(app) {

    class Factory(
        private val app: Application,
        private val alarmId: Int,
        private val practiceSpec: String?,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            WorkoutViewModel(app, alarmId, practiceSpec) as T
    }

    private val container = app.appContainer
    private val repo = container.repository
    private val practice = practiceSpec != null

    private val _ui = MutableStateFlow(RingUiState(practice = practice))
    val ui: StateFlow<RingUiState> = _ui.asStateFlow()

    private val _overlay = MutableStateFlow(OverlayState())
    val overlay: StateFlow<OverlayState> = _overlay.asStateFlow()

    private var engine: WorkoutEngine? = null
    private var alarm: AlarmEntity? = null
    private var difficulty = Difficulty.MEDIUM
    private val startedAt = System.currentTimeMillis()
    private var usedFallback = false
    private var finishing = false
    private var mathAnswer = 0

    @Volatile private var lastCallbackAt = 0L
    @Volatile private var cameraStartedAt = 0L
    @Volatile private var positioningSince = SystemClock.elapsedRealtime()

    init {
        load()
        startWatchdog()
    }

    private fun load() {
        viewModelScope.launch {
            val steps: List<ChallengeStep>
            var label = ""
            var allowFallback = true
            if (practice) {
                steps = Challenge.decode(practiceSpec.orEmpty())
                label = "Treino de teste"
            } else {
                val saved = withContext(Dispatchers.IO) { repo.getAlarm(alarmId) }
                // Só abre o desafio se o serviço realmente está tocando este alarme.
                if (saved == null || container.ringPrefs.activeAlarmId != alarmId) {
                    _ui.update { it.copy(stage = Stage.CLOSED) }
                    return@launch
                }
                alarm = saved
                difficulty = Difficulty.fromName(saved.difficulty)
                label = saved.label
                allowFallback = saved.allowFallback
                steps = saved.steps()
            }
            val plan = steps.ifEmpty { listOf(ChallengeStep(Exercise.PUSH_UP, 10)) }
            val eng = WorkoutEngine(plan)
            engine = eng
            positioningSince = SystemClock.elapsedRealtime()
            _ui.update {
                it.copy(
                    stage = if (practice) Stage.WORKOUT else Stage.WAKE,
                    label = label,
                    plan = plan,
                    allowFallback = allowFallback,
                    workout = eng.snapshot(),
                )
            }
        }
    }

    /** Vigia câmera parada e posição inicial nunca reconhecida, para oferecer a alternativa. */
    private fun startWatchdog() {
        viewModelScope.launch {
            while (isActive) {
                delay(1000)
                val s = _ui.value
                if (s.stage != Stage.WORKOUT || s.fallbackOffered) continue
                val now = SystemClock.elapsedRealtime()
                val started = cameraStartedAt
                if (started > 0 && now - lastCallbackAt > NO_FRAMES_MS && now - started > NO_FRAMES_MS) {
                    onCameraProblem(CameraProblem.NO_FRAMES)
                } else if (!s.workout.active && s.workout.state == WorkoutEngine.State.RUNNING &&
                    now - positioningSince > NOT_DETECTED_MS
                ) {
                    onCameraProblem(CameraProblem.NOT_DETECTED)
                }
            }
        }
    }

    fun onOpenCamera() {
        positioningSince = SystemClock.elapsedRealtime()
        _ui.update { it.copy(stage = Stage.WORKOUT) }
    }

    fun onCameraStarted() {
        val now = SystemClock.elapsedRealtime()
        cameraStartedAt = now
        lastCallbackAt = now
        positioningSince = now
    }

    fun onCameraProblem(problem: CameraProblem) {
        _ui.update { it.copy(problem = problem, fallbackOffered = it.allowFallback) }
    }

    /** Chamado na thread do MediaPipe a cada quadro (frame nulo = nenhuma pessoa). */
    fun onPoseFrame(frame: PoseFrame?, timestampMs: Long) {
        lastCallbackAt = SystemClock.elapsedRealtime()
        val eng = engine ?: return
        if (_ui.value.stage != Stage.WORKOUT) return
        val out = eng.onFrame(frame, timestampMs)
        _overlay.value = OverlayState(out.frame, out.formOk)
        _ui.update { if (it.workout == out.snapshot) it else it.copy(workout = out.snapshot) }
        if (out.stepCompleted) viewModelScope.launch { onStepCompleted(eng) }
    }

    private suspend fun onStepCompleted(eng: WorkoutEngine) {
        if (eng.isLastStep) {
            _ui.update { it.copy(stage = Stage.VALIDATING) }
            delay(1600)
            finish(fallback = false)
        } else {
            delay(2200)
            eng.advance()
            positioningSince = SystemClock.elapsedRealtime()
            _overlay.value = OverlayState()
            _ui.update { it.copy(workout = eng.snapshot()) }
        }
    }

    // ---------- Alternativa segura: desafio de matemática ----------

    fun startFallback() {
        val s = _ui.value
        if (s.stage != Stage.WORKOUT || !s.allowFallback) return
        usedFallback = true
        _overlay.value = OverlayState()
        val needed = when (difficulty) {
            Difficulty.EASY -> 3
            Difficulty.HARD -> 8
            else -> 5
        }
        val problem = newProblem(0, needed, wrong = false)
        _ui.update { it.copy(stage = Stage.MATH, math = problem) }
    }

    fun backToCamera() {
        usedFallback = false
        positioningSince = SystemClock.elapsedRealtime()
        _ui.update { it.copy(stage = Stage.WORKOUT, math = null) }
    }

    fun submitMath(input: String) {
        val current = _ui.value.math ?: return
        val value = input.trim().toIntOrNull()
        if (value != null && value == mathAnswer) {
            val solved = current.solved + 1
            if (solved >= current.needed) {
                _ui.update { it.copy(stage = Stage.VALIDATING, math = null) }
                viewModelScope.launch {
                    delay(1200)
                    finish(fallback = true)
                }
            } else {
                val next = newProblem(solved, current.needed, wrong = false)
                _ui.update { it.copy(math = next) }
            }
        } else {
            // Erro: novo problema (evita acertar chutando a mesma conta).
            val next = newProblem(current.solved, current.needed, wrong = true)
            _ui.update { it.copy(math = next) }
        }
    }

    private fun newProblem(solved: Int, needed: Int, wrong: Boolean): MathState {
        val r = Random
        val (text, answer) = when (difficulty) {
            Difficulty.EASY -> {
                val a = r.nextInt(10, 100)
                val b = r.nextInt(10, 100)
                if (r.nextBoolean()) Pair("$a + $b", a + b)
                else Pair("${maxOf(a, b)} − ${minOf(a, b)}", maxOf(a, b) - minOf(a, b))
            }
            Difficulty.HARD -> {
                val a = r.nextInt(11, 20)
                val b = r.nextInt(6, 15)
                val c = r.nextInt(10, 100)
                Pair("$a × $b + $c", a * b + c)
            }
            else -> {
                val a = r.nextInt(3, 13)
                val b = r.nextInt(6, 16)
                Pair("$a × $b", a * b)
            }
        }
        mathAnswer = answer
        return MathState("$text = ?", solved, needed, wrong)
    }

    // ---------- Conclusão ----------

    /** Salva o histórico e SÓ ENTÃO desliga o alarme (mesmo se o banco falhar). */
    private suspend fun finish(fallback: Boolean) {
        if (finishing) return
        finishing = true
        val results = if (fallback) emptyList() else engine?.results().orEmpty()
        val duration = System.currentTimeMillis() - startedAt
        try {
            withContext(Dispatchers.IO) {
                repo.saveSession(
                    startedAt = startedAt,
                    durationMs = duration,
                    alarmId = if (practice) null else alarmId,
                    mode = if (practice) SessionMode.PRACTICE else SessionMode.ALARM,
                    completed = true,
                    usedFallback = fallback,
                    steps = results,
                )
            }
        } catch (ignored: Exception) {
            // O histórico é secundário: nunca deixe o alarme preso por causa dele.
        } finally {
            if (!practice) AlarmService.stop(getApplication<Application>())
        }
        val reps = results.filter { !it.exercise.isHold }.sumOf { it.amount }
        val plank = results.filter { it.exercise.isHold }.sumOf { it.amount }
        _overlay.value = OverlayState()
        _ui.update {
            it.copy(
                stage = Stage.DONE,
                completion = Completion(duration, reps, plank, fallback, motivation(fallback)),
            )
        }
    }

    fun onFinishClicked() {
        _ui.update { it.copy(stage = Stage.CLOSED) }
    }

    private fun motivation(fallback: Boolean): String =
        if (fallback) "Alarme desligado pelo desafio alternativo. Amanhã, bora tentar com a câmera!"
        else MESSAGES.random()

    private companion object {
        const val NO_FRAMES_MS = 12_000L
        const val NOT_DETECTED_MS = 60_000L
        val MESSAGES = listOf(
            "Treino feito. O dia já começou a seu favor.",
            "Você venceu o colchão. Hoje ninguém te segura.",
            "Sangue circulando, mente acordada. Bora!",
            "Primeira vitória do dia: conquistada.",
            "Quem acorda se movimentando vai mais longe.",
        )
    }
}
