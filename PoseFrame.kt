package com.fitalarm.app.pose

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.sqrt

/** Índices dos 33 pontos do MediaPipe Pose usados pelo app. */
object Lm {
    const val COUNT = 33
    const val NOSE = 0
    const val L_SHOULDER = 11
    const val R_SHOULDER = 12
    const val L_ELBOW = 13
    const val R_ELBOW = 14
    const val L_WRIST = 15
    const val R_WRIST = 16
    const val L_HIP = 23
    const val R_HIP = 24
    const val L_KNEE = 25
    const val R_KNEE = 26
    const val L_ANKLE = 27
    const val R_ANKLE = 28
}

/**
 * Uma pose detectada. x/y são normalizados (0..1) na imagem já girada/espelhada, igual à prévia.
 * wx/wy/wz são as coordenadas 3D "de mundo" (metros) do MediaPipe, usadas para ângulos independentes da vista.
 */
class PoseFrame(
    val x: FloatArray,
    val y: FloatArray,
    val z: FloatArray,
    val vis: FloatArray,
    val wx: FloatArray?,
    val wy: FloatArray?,
    val wz: FloatArray?,
    val aspect: Float,
    val timestampMs: Long,
) {
    /** x em "unidades de altura da imagem": mantém ângulos corretos em imagens não quadradas. */
    fun px(i: Int): Float = x[i] * aspect
    fun py(i: Int): Float = y[i]

    fun visible(i: Int, min: Float = MIN_VISIBILITY): Boolean =
        vis[i] >= min && x[i] >= -0.02f && x[i] <= 1.02f && y[i] >= -0.02f && y[i] <= 1.02f

    companion object {
        const val MIN_VISIBILITY = 0.5f
    }
}

class Side(val s: Int, val e: Int, val w: Int, val h: Int, val k: Int, val a: Int)

object Geo {
    val LEFT = Side(Lm.L_SHOULDER, Lm.L_ELBOW, Lm.L_WRIST, Lm.L_HIP, Lm.L_KNEE, Lm.L_ANKLE)
    val RIGHT = Side(Lm.R_SHOULDER, Lm.R_ELBOW, Lm.R_WRIST, Lm.R_HIP, Lm.R_KNEE, Lm.R_ANKLE)
    val SIDES = listOf(LEFT, RIGHT)

    /** Escolhe o lado do corpo mais visível (o mais próximo da câmera em vistas laterais). */
    fun pickSide(f: PoseFrame, ids: (Side) -> IntArray): Side {
        var l = 0f
        for (i in ids(LEFT)) l += f.vis[i]
        var r = 0f
        for (i in ids(RIGHT)) r += f.vis[i]
        return if (l >= r) LEFT else RIGHT
    }

    fun allVisible(f: PoseFrame, vararg ids: Int): Boolean {
        for (i in ids) if (!f.visible(i)) return false
        return true
    }

    private fun angleOf(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float): Float {
        val n = sqrt(ax * ax + ay * ay + az * az) * sqrt(bx * bx + by * by + bz * bz)
        if (n < 1e-6f) return 180f
        val c = ((ax * bx + ay * by + az * bz) / n).coerceIn(-1f, 1f)
        return Math.toDegrees(acos(c).toDouble()).toFloat()
    }

    /** Ângulo em b (graus) no plano da imagem. 180° = segmento reto. */
    fun angle2(f: PoseFrame, a: Int, b: Int, c: Int): Float =
        angleOf(
            f.px(a) - f.px(b), f.py(a) - f.py(b), 0f,
            f.px(c) - f.px(b), f.py(c) - f.py(b), 0f,
        )

    /** Ângulo em b usando as coordenadas 3D de mundo (cai para 2D se indisponíveis). */
    fun angle3(f: PoseFrame, a: Int, b: Int, c: Int): Float {
        val wx = f.wx
        val wy = f.wy
        val wz = f.wz
        if (wx == null || wy == null || wz == null) return angle2(f, a, b, c)
        return angleOf(
            wx[a] - wx[b], wy[a] - wy[b], wz[a] - wz[b],
            wx[c] - wx[b], wy[c] - wy[b], wz[c] - wz[b],
        )
    }

    /** Inclinação do segmento a→b em relação à horizontal da imagem: 0° deitado, 90° em pé. */
    fun tilt(f: PoseFrame, a: Int, b: Int): Float =
        Math.toDegrees(
            atan2(abs(f.py(b) - f.py(a)), abs(f.px(b) - f.px(a))).toDouble(),
        ).toFloat()
}

/** Suavização exponencial dos pontos para reduzir tremor sem atrasar demais a contagem. */
class PoseSmoother(private val alpha: Float = 0.5f) {
    private var prev: PoseFrame? = null

    fun reset() {
        prev = null
    }

    fun smooth(f: PoseFrame): PoseFrame {
        val p = prev
        if (p == null || f.timestampMs < p.timestampMs || f.timestampMs - p.timestampMs > RESET_GAP_MS) {
            prev = f
            return f
        }
        val out = PoseFrame(
            x = blend(f.x, p.x)!!,
            y = blend(f.y, p.y)!!,
            z = blend(f.z, p.z)!!,
            vis = f.vis,
            wx = blend(f.wx, p.wx),
            wy = blend(f.wy, p.wy),
            wz = blend(f.wz, p.wz),
            aspect = f.aspect,
            timestampMs = f.timestampMs,
        )
        prev = out
        return out
    }

    private fun blend(cur: FloatArray?, old: FloatArray?): FloatArray? {
        if (cur == null) return null
        if (old == null || old.size != cur.size) return cur
        val inv = 1f - alpha
        return FloatArray(cur.size) { alpha * cur[it] + inv * old[it] }
    }

    private companion object {
        const val RESET_GAP_MS = 1500L
    }
}
