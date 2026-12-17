package com.fitalarm.app.ui.editor

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fitalarm.app.appContainer
import com.fitalarm.app.data.AlarmEntity
import com.fitalarm.app.domain.AlarmIntensity
import com.fitalarm.app.domain.Challenge
import com.fitalarm.app.domain.ChallengeStep
import com.fitalarm.app.domain.Days
import com.fitalarm.app.domain.Difficulty
import com.fitalarm.app.domain.Exercise
import com.fitalarm.app.domain.ToneCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AlarmDraft(
    val id: Int = 0,
    val hour: Int = 6,
    val minute: Int = 30,
    val daysMask: Int = Days.WEEKDAYS,
    val enabled: Boolean = true,
    val label: String = "",
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val exercises: Set<Exercise> = setOf(Exercise.PUSH_UP, Exercise.SQUAT),
    val customTargets: Map<Exercise, Int> = emptyMap(),
    val tone: String = ToneCatalog.DEFAULT,
    val intensity: AlarmIntensity = AlarmIntensity.MEDIUM,
    val vibrate: Boolean = true,
    val allowFallback: Boolean = true,
) {
    fun targetOf(exercise: Exercise): Int = customTargets[exercise] ?: Challenge.defaultTarget(exercise)

    val steps: List<ChallengeStep>
        get() = if (difficulty == Difficulty.CUSTOM) {
            exercises.sortedBy { it.ordinal }.map { ChallengeStep(it, targetOf(it)) }
        } else {
            Challenge.forDifficulty(exercises.toList(), difficulty)
        }

    fun toEntity() = AlarmEntity(
        id = id,
        hour = hour,
        minute = minute,
        daysMask = daysMask,
        enabled = enabled,
        label = label.trim(),
        difficulty = difficulty.name,
        challengeSpec = Challenge.encode(steps),
        tone = tone,
        intensity = intensity.name,
        vibrate = vibrate,
        allowFallback = allowFallback,
    )
}

fun AlarmEntity.toDraft(): AlarmDraft {
    val saved = steps()
    return AlarmDraft(
        id = id,
        hour = hour,
        minute = minute,
        daysMask = daysMask,
        enabled = enabled,
        label = label,
        difficulty = Difficulty.fromName(difficulty),
        exercises = saved.map { it.exercise }.toSet(),
        customTargets = saved.associate { it.exercise to it.target },
        tone = tone,
        intensity = AlarmIntensity.fromName(intensity),
        vibrate = vibrate,
        allowFallback = allowFallback,
    )
}

/** Escopo da Activity: o rascunho sobrevive à navegação entre editor, exercícios e dificuldade. */
class EditorViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = app.appContainer.repository

    private val _draft = MutableStateFlow(AlarmDraft())
    val draft: StateFlow<AlarmDraft> = _draft.asStateFlow()

    fun startNew() {
        _draft.value = AlarmDraft()
    }

    fun startEdit(alarm: AlarmEntity) {
        _draft.value = alarm.toDraft()
    }

    private fun edit(transform: (AlarmDraft) -> AlarmDraft) = _draft.update(transform)

    fun setTime(hour: Int, minute: Int) = edit { it.copy(hour = hour, minute = minute) }
    fun setDays(mask: Int) = edit { it.copy(daysMask = mask) }
    fun setLabel(label: String) = edit { it.copy(label = label.take(40)) }
    fun setDifficulty(difficulty: Difficulty) = edit { it.copy(difficulty = difficulty) }
    fun setTone(tone: String) = edit { it.copy(tone = tone) }
    fun setIntensity(intensity: AlarmIntensity) = edit { it.copy(intensity = intensity) }
    fun setVibrate(value: Boolean) = edit { it.copy(vibrate = value) }
    fun setAllowFallback(value: Boolean) = edit { it.copy(allowFallback = value) }

    fun toggleExercise(exercise: Exercise) = edit {
        val next = if (exercise in it.exercises) it.exercises - exercise else it.exercises + exercise
        it.copy(exercises = next)
    }

    fun setCustomTarget(exercise: Exercise, target: Int) = edit {
        it.copy(customTargets = it.customTargets + (exercise to target))
    }

    /** Salva e devolve o id (útil para "testar agora" sem sair da tela). */
    fun save(onSaved: (Int) -> Unit) {
        val current = _draft.value
        if (current.exercises.isEmpty()) return
        viewModelScope.launch {
            val id = repo.saveAlarm(current.toEntity())
            _draft.update { it.copy(id = id) }
            onSaved(id)
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = _draft.value.id
        viewModelScope.launch {
            if (id != 0) repo.deleteAlarm(id)
            onDone()
        }
    }
}
