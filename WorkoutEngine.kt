package com.fitalarm.app.pose

import com.fitalarm.app.domain.ChallengeStep
import com.fitalarm.app.domain.Exercise
import com.fitalarm.app.domain.StepResult

/**
 * Orquestra as etapas do desafio. Recebe quadros da câmera (thread do MediaPipe) e produz
 * o estado para a interface. Toda a lógica de contagem fica nos [ExerciseTracker]s.
 */
class WorkoutEngine(val steps: List<ChallengeStep>) {
    enum class State { RUNNING, STEP_DONE, ALL_DONE }

    data class Snapshot(
        val stepIndex: Int = 0,
        val stepCount: Int = 0,
        val exercise: Exercise = Exercise.PUSH_UP,
        val target: Int = 0,
        /** Repetições feitas (ou segundos segurados, na prancha). */
        val progress: Int = 0,
        val active: Boolean = false,
        val feedback: Feedback = Feedback.NONE,
        val movement: Float = 0f,
        val bodyVisible: Boolean = false,
        val personVisible: Boolean = false,
        val state: State = State.RUNNING,
    )

    class Output(
        val snapshot: Snapshot,
        /** Quadro suavizado, para desenhar o esqueleto. */
        val frame: PoseFrame?,
        val formOk: Boolean,
        val repCounted: Boolean,
        val stepCompleted: Boolean,
    )

    private var index = 0
    private var tracker: ExerciseTracker = Trackers.create(steps.first())
    private val smoother = PoseSmoother()
    private var state = State.RUNNING
    private var shown = Feedback.NONE
    private var shownUntil = 0L
    private var personVisible = false
    private var bodyVisible = false
    private var movement = 0f
    private val completed = ArrayList<StepResult>()

    val isLastStep: Boolean @Synchronized get() = index == steps.lastIndex

    @Synchronized
    fun results(): List<StepResult> = completed.toList()

    @Synchronized
    fun snapshot(): Snapshot = buildSnapshot()

    @Synchronized
    fun onFrame(raw: PoseFrame?, nowMs: Long): Output {
        if (state != State.RUNNING) return Output(buildSnapshot(), null, true, false, false)

        val frame = if (raw != null) smoother.smooth(raw) else null
        val r = tracker.update(frame, nowMs)
        personVisible = frame != null
        bodyVisible = r.bodyVisible
        movement = r.movement

        if (r.feedback != Feedback.NONE) {
            shown = r.feedback
            shownUntil = nowMs + r.feedback.holdMs
        } else if (nowMs >= shownUntil) {
            shown = Feedback.NONE
        }

        var stepDone = false
        if (tracker.isComplete) {
            val amount = if (tracker.exercise.isHold) tracker.holdSeconds else tracker.reps
            completed.add(StepResult(tracker.exercise, amount))
            state = if (index == steps.lastIndex) State.ALL_DONE else State.STEP_DONE
            stepDone = true
        }
        return Output(buildSnapshot(), frame, r.formOk, r.repCounted, stepDone)
    }

    /** Passa para a próxima etapa (chamado depois da pausa entre exercícios). */
    @Synchronized
    fun advance() {
        if (index >= steps.lastIndex) return
        index++
        tracker = Trackers.create(steps[index])
        smoother.reset()
        shown = Feedback.NONE
        shownUntil = 0L
        movement = 0f
        state = State.RUNNING
    }

    private fun buildSnapshot(): Snapshot {
        val step = steps[index]
        return Snapshot(
            stepIndex = index,
            stepCount = steps.size,
            exercise = step.exercise,
            target = step.target,
            progress = if (step.exercise.isHold) tracker.holdSeconds else tracker.reps,
            active = tracker.active,
            feedback = shown,
            movement = Math.round(movement * 20f) / 20f,
            bodyVisible = bodyVisible,
            personVisible = personVisible,
            state = state,
        )
    }
}
