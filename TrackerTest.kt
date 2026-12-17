package com.fitalarm.app.pose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Movimentos sintéticos (esqueleto cinemático + ruído gaussiano + suavização, como no app) para
 * verificar a contagem e, principalmente, que trapaças e formas incorretas NÃO contam.
 * Unidade das coordenadas: altura da imagem; y cresce para baixo.
 */
private typealias Pts = Map<Int, Pair<Float, Float>>

class TrackerTest {
    private val nose = Lm.NOSE
    private val ls = Lm.L_SHOULDER; private val rs = Lm.R_SHOULDER
    private val le = Lm.L_ELBOW; private val re = Lm.R_ELBOW
    private val lw = Lm.L_WRIST; private val rw = Lm.R_WRIST
    private val lh = Lm.L_HIP; private val rh = Lm.R_HIP
    private val lk = Lm.L_KNEE; private val rk = Lm.R_KNEE
    private val la = Lm.L_ANKLE; private val ra = Lm.R_ANKLE

    private fun rad(deg: Float) = Math.toRadians(deg.toDouble()).toFloat()

    private fun frame(ts: Long, pts: Pts, noise: Float, rnd: Random): PoseFrame {
        val aspect = 1.333f
        val x = FloatArray(Lm.COUNT)
        val y = FloatArray(Lm.COUNT)
        val vis = FloatArray(Lm.COUNT)
        for ((i, p) in pts) {
            x[i] = (p.first + (rnd.nextGaussian() * noise).toFloat()) / aspect
            y[i] = p.second + (rnd.nextGaussian() * noise).toFloat()
            vis[i] = 0.95f
        }
        return PoseFrame(x, y, FloatArray(Lm.COUNT), vis, null, null, null, aspect, ts)
    }

    private fun <T : ExerciseTracker> run(
        tracker: T,
        repSeconds: Float,
        reps: Int,
        noise: Float = 0.006f,
        gen: (Float) -> Pts,
    ): T {
        val fps = 20
        val warm = 1.5f
        val rnd = Random(7)
        val smoother = PoseSmoother()
        val total = ((warm + repSeconds * reps + 1f) * fps).toInt()
        for (i in 0 until total) {
            val ts = i * 1000L / fps
            val t = i.toFloat() / fps
            val ph = maxOf(0f, t - warm) / repSeconds
            val phase = if (t < warm || ph >= reps) 0f
            else ((1.0 - cos(2.0 * PI * (ph % 1f))) / 2.0).toFloat()
            tracker.update(smoother.smooth(frame(ts, gen(phase), noise, rnd)), ts)
        }
        return tracker
    }

    // ---------- geradores ----------

    /** Flexão de lado: h = altura do ombro (0,296 = braços estendidos, ~0,17 = peito no chão). */
    private fun pushPts(h: Float, sag: Float = 0f): Pts {
        val u = 0.167f; val fo = 0.13f; val torso = 0.26f; val thigh = 0.22f; val shank = 0.22f
        val total = torso + thigh + shank
        val gy = 0.86f
        val ankle = Pair(1.15f, gy - 0.03f)
        val sx = ankle.first - sqrt(maxOf(total * total - (h - 0.03f) * (h - 0.03f), 1e-6f))
        val shoulder = Pair(sx, gy - h)
        val wrist = Pair(sx, gy)
        val dx = wrist.first - shoulder.first
        val dy = wrist.second - shoulder.second
        val dd = hypot(dx, dy)
        val a = (u * u - fo * fo + dd * dd) / (2 * dd)
        val hh = sqrt(maxOf(u * u - a * a, 0f))
        val mx = shoulder.first + a * dx / dd
        val my = shoulder.second + a * dy / dd
        var elbow = Pair(mx + hh * dy / dd, my - hh * dx / dd)
        if (elbow.first < shoulder.first) elbow = Pair(mx - hh * dy / dd, my + hh * dx / dd)
        val t = torso / total
        val hip = Pair(
            shoulder.first + (ankle.first - shoulder.first) * t,
            shoulder.second + (ankle.second - shoulder.second) * t + sag,
        )
        val knee = Pair(hip.first + (ankle.first - hip.first) * 0.5f, hip.second + (ankle.second - hip.second) * 0.5f)
        return mapOf(
            ls to shoulder, rs to Pair(shoulder.first + 0.01f, shoulder.second),
            le to elbow, re to Pair(elbow.first + 0.01f, elbow.second),
            lw to wrist, rw to Pair(wrist.first + 0.01f, wrist.second),
            lh to hip, rh to Pair(hip.first + 0.01f, hip.second),
            lk to knee, rk to knee, la to ankle, ra to ankle,
            nose to Pair(shoulder.first - 0.1f, shoulder.second - 0.03f),
        )
    }

    /** Agachamento de lado, k = ângulo do joelho (172 em pé, ~87 no fundo). */
    private fun squatPts(k: Float): Pts {
        val ankle = Pair(0.7f, 0.9f)
        val beta = rad(minOf(40f, 0.4f * (180f - k)))
        val knee = Pair(ankle.first - 0.22f * sin(beta), ankle.second - 0.22f * cos(beta))
        val th2 = (Math.toRadians(90.0) - beta - Math.toRadians(k.toDouble())).toFloat()
        val hip = Pair(knee.first + 0.22f * cos(th2), knee.second + 0.22f * sin(th2))
        val gam = rad(minOf(60f, 0.5f * (180f - k)))
        val shoulder = Pair(hip.first - 0.26f * sin(gam), hip.second - 0.26f * cos(gam))
        return mapOf(
            ls to shoulder, rs to shoulder, lh to hip, rh to hip, lk to knee, rk to knee, la to ankle, ra to ankle,
            nose to Pair(shoulder.first - 0.05f, shoulder.second - 0.12f),
            le to shoulder, re to shoulder, lw to shoulder, rw to shoulder,
        )
    }

    /** Polichinelo de frente: armA = elevação do braço (5 = baixo, 170 = acima da cabeça), legB = abertura da perna. */
    private fun jackPts(armA: Float, legB: Float, cx: Float = 0.67f): Pts {
        val sy = 0.32f; val hy = 0.56f; val sw = 0.117f; val hw = 0.08f; val arm = 0.30f; val leg = 0.38f
        val p = HashMap<Int, Pair<Float, Float>>()
        p[nose] = Pair(cx, 0.2f)
        val sides = listOf(-1f to intArrayOf(ls, le, lw, lh, lk, la), 1f to intArrayOf(rs, re, rw, rh, rk, ra))
        for ((sgn, ids) in sides) {
            val sx = cx + sgn * sw
            p[ids[0]] = Pair(sx, sy)
            val a = rad(armA)
            val wrist = Pair(sx + sgn * arm * sin(a), sy + arm * cos(a))
            p[ids[2]] = wrist
            p[ids[1]] = Pair((sx + wrist.first) / 2f, (sy + wrist.second) / 2f)
            val hx = cx + sgn * hw
            p[ids[3]] = Pair(hx, hy)
            val b = rad(legB)
            val ankle = Pair(hx + sgn * leg * sin(b), hy + leg * cos(b))
            p[ids[5]] = ankle
            p[ids[4]] = Pair((hx + ankle.first) / 2f, (hy + ankle.second) / 2f)
        }
        return p
    }

    /** Abdominal de lado: tau = inclinação do tronco (6 = deitado, 80 = quase sentado). */
    private fun situpPts(tau: Float): Pts {
        val hip = Pair(0.8f, 0.80f)
        val t = rad(tau)
        val shoulder = Pair(hip.first - 0.26f * cos(t), hip.second - 0.26f * sin(t))
        val knee = Pair(hip.first + 0.22f * cos(rad(50f)), hip.second - 0.22f * sin(rad(50f)))
        val ankle = Pair(knee.first + 0.12f, 0.82f)
        return mapOf(
            ls to shoulder, rs to shoulder, lh to hip, rh to hip, lk to knee, rk to knee, la to ankle, ra to ankle,
            nose to Pair(shoulder.first - 0.1f, shoulder.second - 0.05f),
            le to shoulder, re to shoulder, lw to shoulder, rw to shoulder,
        )
    }

    // ---------- contagem correta ----------

    @Test fun pushUps_countsEveryFullRep() {
        val t = run(PushUpTracker(10), 2.0f, 10) { p -> pushPts(0.296f - 0.12f * p) }
        assertEquals(10, t.reps)
    }

    @Test fun pushUps_countsWithNoisyPose() {
        val t = run(PushUpTracker(10), 2.0f, 10, noise = 0.02f) { p -> pushPts(0.296f - 0.12f * p) }
        assertEquals(10, t.reps)
    }

    @Test fun squats_countsEveryFullRep() {
        val t = run(SquatTracker(10), 2.5f, 10) { p -> squatPts(172f - 85f * p) }
        assertEquals(10, t.reps)
    }

    @Test fun jumpingJacks_countsFullCycles_evenFast() {
        assertEquals(10, run(JumpingJackTracker(10), 1.0f, 10) { p -> jackPts(5f + 165f * p, 3f + 24f * p) }.reps)
        assertEquals(10, run(JumpingJackTracker(10), 0.6f, 10) { p -> jackPts(5f + 165f * p, 3f + 24f * p) }.reps)
    }

    @Test fun sitUps_countsEveryFullRep() {
        val t = run(SitUpTracker(10), 2.5f, 10) { p -> situpPts(6f + 74f * p) }
        assertEquals(10, t.reps)
    }

    @Test fun plank_accumulatesHoldTime() {
        val t = run(PlankTracker(100), 1f, 20) { pushPts(0.17f) }
        assertTrue("hold=${t.holdSeconds}", t.holdSeconds in 19..22)
    }

    // ---------- trapaças e forma incorreta: NÃO podem contar ----------

    @Test fun pushUps_shallowRepsDoNotCount() {
        assertEquals(0, run(PushUpTracker(10), 2.0f, 10) { p -> pushPts(0.296f - 0.045f * p) }.reps)
    }

    @Test fun pushUps_sagHipsDoNotCount() {
        assertEquals(0, run(PushUpTracker(10), 2.0f, 10) { p -> pushPts(0.296f - 0.12f * p, sag = 0.10f) }.reps)
    }

    @Test fun pushUps_wavingArmsWhileStandingDoesNotCount() {
        assertEquals(0, run(PushUpTracker(10), 1.0f, 10) { p -> jackPts(5f + 165f * p, 3f) }.reps)
    }

    @Test fun squats_shallowRepsDoNotCount() {
        assertEquals(0, run(SquatTracker(10), 2.5f, 10) { p -> squatPts(172f - 42f * p) }.reps)
    }

    @Test fun jumpingJacks_onlyArmsOrOnlyLegsDoNotCount() {
        assertEquals(0, run(JumpingJackTracker(10), 1.0f, 10) { p -> jackPts(5f + 165f * p, 3f) }.reps)
        assertEquals(0, run(JumpingJackTracker(10), 1.0f, 10) { p -> jackPts(5f, 3f + 24f * p) }.reps)
    }

    @Test fun sitUps_shallowCrunchDoesNotCount() {
        assertEquals(0, run(SitUpTracker(10), 2.5f, 10) { p -> situpPts(6f + 29f * p) }.reps)
    }

    @Test fun plank_sagDoesNotRunTheClock() {
        assertEquals(0, run(PlankTracker(100), 1f, 20) { pushPts(0.17f, sag = 0.12f) }.holdSeconds)
    }
}
