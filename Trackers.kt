package com.fitalarm.app.pose

import com.fitalarm.app.domain.ChallengeStep
import com.fitalarm.app.domain.Exercise
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class TrackerResult(
    /** Posição inicial reconhecida: a contagem está valendo. */
    val active: Boolean,
    val feedback: Feedback,
    /** Forma correta no momento (pinta o esqueleto de verde ou âmbar). */
    val formOk: Boolean = true,
    /** 0 = posição de repouso/topo, 1 = fundo do movimento. */
    val movement: Float = 0f,
    val bodyVisible: Boolean = true,
    val repCounted: Boolean = false,
)

/**
 * Acumula tempo contínuo "ok" para confirmar uma posição. Frames ruins isolados apenas
 * fazem o acumulado decair (2x mais rápido que sobe), o que tolera ruído do detector.
 */
class HoldGate(private val holdMs: Long) {
    private var acc = 0L
    private var last = -1L

    fun feed(ok: Boolean, nowMs: Long): Boolean {
        val dt = if (last < 0L) 0L else min(nowMs - last, 200L)
        last = nowMs
        acc = if (ok) acc + dt else max(0L, acc - 2 * dt)
        return acc >= holdMs
    }

    fun reset() {
        acc = 0L
        last = -1L
    }
}

abstract class ExerciseTracker(val exercise: Exercise, protected val target: Int) {
    var reps: Int = 0
        protected set
    var holdMs: Long = 0L
        protected set
    var active: Boolean = false
        protected set

    private var lastSeen = -1L

    val holdSeconds: Int get() = (holdMs / 1000L).toInt()
    val isComplete: Boolean get() = if (exercise.isHold) holdSeconds >= target else reps >= target

    /** [frame] nulo = nenhuma pessoa detectada neste instante. */
    fun update(frame: PoseFrame?, nowMs: Long): TrackerResult {
        if (frame == null) {
            if (active && lastSeen >= 0L && nowMs - lastSeen > LOST_MS) deactivate()
            onLost()
            return TrackerResult(active, Feedback.NO_PERSON, formOk = true, bodyVisible = false)
        }
        lastSeen = nowMs
        return evaluate(frame, nowMs)
    }

    protected abstract fun evaluate(f: PoseFrame, now: Long): TrackerResult
    protected open fun onLost() {}
    protected open fun deactivate() {
        active = false
    }

    protected fun notVisible(): TrackerResult =
        TrackerResult(active, Feedback.SHOW_FULL_BODY, formOk = true, bodyVisible = false)

    private companion object {
        const val LOST_MS = 2500L
    }
}

/** Flexões: corpo horizontal + alinhado, cotovelo vai abaixo de 100° e volta acima de 150°. */
class PushUpTracker(target: Int) : ExerciseTracker(Exercise.PUSH_UP, target) {
    private enum class Phase { UP, DOWN }

    private val gate = HoldGate(700L)
    private var phase = Phase.UP
    private var minElbow = 180f
    private var broken = false
    private var downAt = 0L
    private var offPoseAt = -1L
    private var depthMs = 0L
    private var lastTs = -1L

    override fun deactivate() {
        super.deactivate()
        gate.reset()
        phase = Phase.UP
        offPoseAt = -1L
    }

    override fun evaluate(f: PoseFrame, now: Long): TrackerResult {
        val side = Geo.pickSide(f) { intArrayOf(it.s, it.e, it.w, it.h, it.k, it.a) }
        if (!Geo.allVisible(f, side.s, side.e, side.w, side.h, side.k, side.a)) {
            gate.reset()
            return notVisible()
        }
        val dt = if (lastTs < 0L) 0L else min(now - lastTs, 200L)
        lastTs = now
        val tilt = Geo.tilt(f, side.s, side.h)
        val body = Geo.angle2(f, side.s, side.h, side.a)
        val elbow = Geo.angle2(f, side.s, side.e, side.w)
        val horizontal = tilt <= 40f
        val movement = ((165f - elbow) / 75f).coerceIn(0f, 1f)

        if (!active) {
            val ok = horizontal && elbow >= 150f && body >= 145f
            if (gate.feed(ok, now)) {
                active = true
                phase = Phase.UP
                offPoseAt = -1L
                return TrackerResult(true, Feedback.READY, movement = movement)
            }
            val fb = when {
                !horizontal -> Feedback.GET_PUSHUP_POSITION
                body < 145f -> Feedback.KEEP_BODY_STRAIGHT
                elbow < 150f -> Feedback.EXTEND_ARMS
                else -> Feedback.NONE
            }
            return TrackerResult(false, fb, formOk = ok, movement = movement)
        }

        if (!horizontal) {
            if (offPoseAt < 0L) offPoseAt = now
            if (now - offPoseAt > 1500L) deactivate()
            return TrackerResult(active, Feedback.GET_PUSHUP_POSITION, formOk = false, movement = movement)
        }
        offPoseAt = -1L

        var feedback = Feedback.NONE
        var counted = false
        if (phase == Phase.UP) {
            if (elbow < 130f) {
                phase = Phase.DOWN
                minElbow = elbow
                broken = false
                downAt = now
                depthMs = 0L
            }
        } else {
            minElbow = min(minElbow, elbow)
            // Precisa PERMANECER fundo (não só um quadro ruidoso abaixo do limite).
            if (elbow <= 100f) depthMs += dt
            if (body < 140f) broken = true
            if (elbow >= 150f) {
                when {
                    minElbow <= 100f && depthMs >= MIN_DEPTH_MS && !broken && now - downAt >= 500L -> {
                        reps++
                        counted = true
                        feedback = Feedback.REP_OK
                    }
                    broken -> feedback = Feedback.KEEP_BODY_STRAIGHT
                    else -> feedback = Feedback.PUSHUP_LOWER
                }
                phase = Phase.UP
            } else if (broken) {
                feedback = Feedback.KEEP_BODY_STRAIGHT
            } else if (minElbow <= 100f && elbow > minElbow + 35f) {
                feedback = Feedback.EXTEND_ARMS
            }
        }
        return TrackerResult(true, feedback, formOk = !broken, movement = movement, repCounted = counted)
    }

    private companion object {
        const val MIN_DEPTH_MS = 200L
    }
}

/** Agachamentos: usa o ângulo 3D dos DOIS joelhos (vale de frente ou de lado) e exige tronco ereto. */
class SquatTracker(target: Int) : ExerciseTracker(Exercise.SQUAT, target) {
    private enum class Phase { UP, DOWN }

    private val gate = HoldGate(700L)
    private var phase = Phase.UP
    private var minKnee = 180f
    private var downAt = 0L
    private var torsoBad = false
    private var depthMs = 0L
    private var lastTs = -1L

    override fun deactivate() {
        super.deactivate()
        gate.reset()
        phase = Phase.UP
    }

    override fun evaluate(f: PoseFrame, now: Long): TrackerResult {
        val knees = ArrayList<Float>(2)
        for (s in Geo.SIDES) {
            if (Geo.allVisible(f, s.h, s.k, s.a)) knees.add(Geo.angle3(f, s.h, s.k, s.a))
        }
        val torsoSides = Geo.SIDES.filter { f.visible(it.s) && f.visible(it.h) }
        if (knees.isEmpty() || torsoSides.isEmpty()) {
            gate.reset()
            return notVisible()
        }
        val dt = if (lastTs < 0L) 0L else min(now - lastTs, 200L)
        lastTs = now
        val kMax = knees.max() // joelho "mais esticado": os dois precisam dobrar
        val kMin = knees.min() // joelho "mais dobrado": os dois precisam esticar
        val hx = torsoSides.map { f.px(it.h) }.average().toFloat()
        val hy = torsoSides.map { f.py(it.h) }.average().toFloat()
        val sx = torsoSides.map { f.px(it.s) }.average().toFloat()
        val sy = torsoSides.map { f.py(it.s) }.average().toFloat()
        val torsoFromVertical = Math.toDegrees(atan2(abs(sx - hx), hy - sy).toDouble()).toFloat()
        val upright = torsoFromVertical <= 70f
        val movement = ((170f - kMax) / 70f).coerceIn(0f, 1f)

        if (!active) {
            if (gate.feed(upright && kMin >= 155f, now)) {
                active = true
                phase = Phase.UP
                return TrackerResult(true, Feedback.READY, movement = movement)
            }
            return TrackerResult(false, Feedback.GET_STANDING, formOk = upright, movement = movement)
        }

        var feedback = Feedback.NONE
        var counted = false
        if (!upright) {
            torsoBad = true
            feedback = Feedback.KEEP_TORSO_UP
        }
        if (phase == Phase.UP) {
            torsoBad = false
            if (kMax < 140f && upright) {
                phase = Phase.DOWN
                minKnee = kMax
                downAt = now
                torsoBad = false
                depthMs = 0L
            }
        } else {
            minKnee = min(minKnee, kMax)
            if (kMax <= 112f) depthMs += dt
            if (kMin >= 155f) {
                when {
                    minKnee <= 112f && depthMs >= MIN_DEPTH_MS && !torsoBad && now - downAt >= 600L -> {
                        reps++
                        counted = true
                        feedback = Feedback.REP_OK
                    }
                    torsoBad -> feedback = Feedback.KEEP_TORSO_UP
                    else -> feedback = Feedback.SQUAT_LOWER
                }
                phase = Phase.UP
            }
        }
        return TrackerResult(true, feedback, formOk = !torsoBad, movement = movement, repCounted = counted)
    }

    private companion object {
        const val MIN_DEPTH_MS = 200L
    }
}

/** Polichinelos: braços E pernas precisam abrir juntos e fechar juntos (só braços ou só pernas não conta). */
class JumpingJackTracker(target: Int) : ExerciseTracker(Exercise.JUMPING_JACK, target) {
    private enum class Phase { CLOSED, OPEN }

    private val gate = HoldGate(500L)
    private var phase = Phase.CLOSED
    private var openedAt = 0L
    private var partialSince = -1L

    override fun deactivate() {
        super.deactivate()
        gate.reset()
        phase = Phase.CLOSED
        partialSince = -1L
    }

    override fun evaluate(f: PoseFrame, now: Long): TrackerResult {
        if (!Geo.allVisible(
                f, Lm.NOSE, Lm.L_SHOULDER, Lm.R_SHOULDER, Lm.L_WRIST, Lm.R_WRIST,
                Lm.L_HIP, Lm.R_HIP, Lm.L_ANKLE, Lm.R_ANKLE,
            )
        ) {
            gate.reset()
            return notVisible()
        }
        val mx = (f.px(Lm.L_SHOULDER) + f.px(Lm.R_SHOULDER)) / 2f
        val my = (f.py(Lm.L_SHOULDER) + f.py(Lm.R_SHOULDER)) / 2f
        val hx = (f.px(Lm.L_HIP) + f.px(Lm.R_HIP)) / 2f
        val hy = (f.py(Lm.L_HIP) + f.py(Lm.R_HIP)) / 2f
        val torso = hypot(mx - hx, my - hy)
        val shoulderW = abs(f.px(Lm.L_SHOULDER) - f.px(Lm.R_SHOULDER))
        if (torso < 1e-4f || shoulderW < 0.5f * torso) {
            gate.reset()
            return TrackerResult(active, Feedback.FACE_CAMERA, formOk = false)
        }
        val armL = (f.py(Lm.L_SHOULDER) - f.py(Lm.L_WRIST)) / torso
        val armR = (f.py(Lm.R_SHOULDER) - f.py(Lm.R_WRIST)) / torso
        val feet = abs(f.px(Lm.L_ANKLE) - f.px(Lm.R_ANKLE)) / shoulderW
        val closed = max(armL, armR) < -0.35f && feet < 1.15f
        val armsUp = f.py(Lm.L_WRIST) < f.py(Lm.NOSE) && f.py(Lm.R_WRIST) < f.py(Lm.NOSE)
        val legsApart = feet >= 1.5f
        val opened = armsUp && legsApart
        val armScore = ((min(armL, armR) + 0.5f) / 1.2f).coerceIn(0f, 1f)
        val feetScore = ((feet - 0.8f) / 0.8f).coerceIn(0f, 1f)
        val movement = 0.5f * armScore + 0.5f * feetScore

        if (!active) {
            if (gate.feed(closed, now)) {
                active = true
                phase = Phase.CLOSED
                return TrackerResult(true, Feedback.READY, movement = movement)
            }
            return TrackerResult(false, Feedback.GET_STANDING_JACK, formOk = closed, movement = movement)
        }

        var feedback = Feedback.NONE
        var counted = false
        if (phase == Phase.CLOSED) {
            if (opened) {
                phase = Phase.OPEN
                openedAt = now
                partialSince = -1L
            } else if (armsUp != legsApart) {
                // Só braços ou só pernas por um tempo: orienta sem contar.
                if (partialSince < 0L) partialSince = now
                if (now - partialSince >= 700L) {
                    feedback = if (armsUp) Feedback.JACK_LEGS else Feedback.JACK_ARMS
                }
            } else {
                partialSince = -1L
            }
        } else if (closed) {
            if (now - openedAt >= 250L) {
                reps++
                counted = true
                feedback = Feedback.REP_OK
            }
            phase = Phase.CLOSED
        }
        return TrackerResult(true, feedback, formOk = true, movement = movement, repCounted = counted)
    }
}

/** Abdominais: o tronco precisa partir deitado (<25°), passar de 60° (quase sentado) e voltar a deitar. */
class SitUpTracker(target: Int) : ExerciseTracker(Exercise.SIT_UP, target) {
    private enum class Phase { LYING, RISING }

    private val gate = HoldGate(700L)
    private var phase = Phase.LYING
    private var reachedTop = false
    private var risingAt = 0L
    private var topMs = 0L
    private var lastTs = -1L

    override fun deactivate() {
        super.deactivate()
        gate.reset()
        phase = Phase.LYING
    }

    override fun evaluate(f: PoseFrame, now: Long): TrackerResult {
        val side = Geo.pickSide(f) { intArrayOf(it.s, it.h, it.k) }
        if (!Geo.allVisible(f, side.s, side.h, side.k)) {
            gate.reset()
            return notVisible()
        }
        val dt = if (lastTs < 0L) 0L else min(now - lastTs, 200L)
        lastTs = now
        val incl = Geo.tilt(f, side.h, side.s)
        val above = f.py(side.s) < f.py(side.h)
        val movement = (incl / 65f).coerceIn(0f, 1f)

        if (!active) {
            if (gate.feed(incl <= 25f, now)) {
                active = true
                phase = Phase.LYING
                return TrackerResult(true, Feedback.READY, movement = movement)
            }
            return TrackerResult(false, Feedback.GET_LYING, formOk = incl <= 25f, movement = movement)
        }

        var feedback = Feedback.NONE
        var counted = false
        if (phase == Phase.LYING) {
            if (incl > 35f) {
                phase = Phase.RISING
                reachedTop = false
                risingAt = now
                topMs = 0L
            }
        } else {
            if (incl >= 60f && above) topMs += dt
            if (topMs >= 150L) reachedTop = true
            if (incl <= 28f) {
                if (reachedTop && now - risingAt >= 600L) {
                    reps++
                    counted = true
                    feedback = Feedback.REP_OK
                } else {
                    feedback = Feedback.SITUP_HIGHER
                }
                phase = Phase.LYING
            }
        }
        return TrackerResult(true, feedback, formOk = true, movement = movement, repCounted = counted)
    }
}

/** Prancha: o cronômetro só corre com o corpo horizontal e alinhado; pausa se o quadril cair ou subir. */
class PlankTracker(target: Int) : ExerciseTracker(Exercise.PLANK, target) {
    private val gate = HoldGate(800L)
    private var lastTs = -1L
    private var invalidSince = -1L

    override fun onLost() {
        lastTs = -1L
    }

    override fun deactivate() {
        super.deactivate()
        gate.reset()
        invalidSince = -1L
    }

    override fun evaluate(f: PoseFrame, now: Long): TrackerResult {
        val side = Geo.pickSide(f) { intArrayOf(it.s, it.h, it.k, it.a) }
        if (!Geo.allVisible(f, side.s, side.h, side.k, side.a)) {
            gate.reset()
            lastTs = -1L
            return notVisible()
        }
        val tilt = Geo.tilt(f, side.s, side.h)
        val body = Geo.angle2(f, side.s, side.h, side.a)
        val horizontal = tilt <= 35f
        val valid = horizontal && body >= 150f
        val dt = if (lastTs < 0L) 0L else min(now - lastTs, 400L)
        lastTs = now

        val feedback = when {
            valid -> Feedback.NONE
            !horizontal -> Feedback.GET_PLANK_POSITION
            else -> hipsFeedback(f, side)
        }

        if (!active) {
            if (gate.feed(valid, now)) {
                active = true
                invalidSince = -1L
                return TrackerResult(true, Feedback.READY, formOk = true)
            }
            return TrackerResult(false, feedback, formOk = valid)
        }
        if (valid) {
            holdMs += dt
            invalidSince = -1L
            return TrackerResult(true, Feedback.NONE, formOk = true)
        }
        if (invalidSince < 0L) invalidSince = now
        if (now - invalidSince > 3000L) deactivate()
        return TrackerResult(active, feedback, formOk = false)
    }

    private fun hipsFeedback(f: PoseFrame, side: Side): Feedback {
        val dx = f.px(side.a) - f.px(side.s)
        val yLine = if (abs(dx) < 1e-4f) f.py(side.s)
        else f.py(side.s) + (f.py(side.a) - f.py(side.s)) * (f.px(side.h) - f.px(side.s)) / dx
        return if (f.py(side.h) > yLine) Feedback.PLANK_HIPS_UP else Feedback.PLANK_HIPS_DOWN
    }
}

object Trackers {
    fun create(step: ChallengeStep): ExerciseTracker = when (step.exercise) {
        Exercise.PUSH_UP -> PushUpTracker(step.target)
        Exercise.SQUAT -> SquatTracker(step.target)
        Exercise.JUMPING_JACK -> JumpingJackTracker(step.target)
        Exercise.SIT_UP -> SitUpTracker(step.target)
        Exercise.PLANK -> PlankTracker(step.target)
    }
}
