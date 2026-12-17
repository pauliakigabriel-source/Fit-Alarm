package com.fitalarm.app.pose

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import java.io.IOException

object PoseConfig {
    /** Usa o modelo mais preciso presente em src/main/assets (veja o README para trocar). */
    private val MODELS = listOf(
        "pose_landmarker_full.task",
        "pose_landmarker_lite.task",
        "pose_landmarker_heavy.task",
    )

    fun pickModelAsset(context: Context): String? {
        val names = try {
            context.assets.list("")?.toSet() ?: emptySet()
        } catch (e: IOException) {
            emptySet()
        }
        return MODELS.firstOrNull { it in names }
    }
}

/**
 * Pose Landmarker do MediaPipe em modo LIVE_STREAM, 100% local (sem rede).
 * [onFrame] recebe a pose já normalizada, ou null quando não há pessoa no quadro.
 */
class PoseLandmarkerHelper(
    private val context: Context,
    private val onFrame: (PoseFrame?, Long) -> Unit,
    private val onProblem: (CameraProblem) -> Unit,
) {
    @Volatile
    private var landmarker: PoseLandmarker? = null

    @Volatile
    private var closed = false
    private var lastTimestamp = 0L

    /** Carrega o modelo (pode levar ~1 s): chame fora da thread principal. */
    fun setup() {
        val asset = PoseConfig.pickModelAsset(context)
        if (asset == null) {
            onProblem(CameraProblem.MODEL_MISSING)
            return
        }
        try {
            val base = BaseOptions.builder()
                .setModelAssetPath(asset)
                .setDelegate(Delegate.CPU)
                .build()
            val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(base)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumPoses(1)
                .setMinPoseDetectionConfidence(0.5f)
                .setMinPosePresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .setResultListener(this::onResult)
                .setErrorListener(this::onError)
                .build()
            val created = PoseLandmarker.createFromOptions(context, options)
            if (closed) created.close() else landmarker = created
        } catch (t: Throwable) {
            Log.e(TAG, "Não foi possível iniciar o Pose Landmarker", t)
            onProblem(CameraProblem.MODEL_MISSING)
        }
    }

    /** Chamado pelo ImageAnalysis a cada quadro. Sempre fecha o [imageProxy]. */
    fun detect(imageProxy: ImageProxy, mirror: Boolean) {
        val lm = landmarker
        if (lm == null || closed) {
            imageProxy.close()
            return
        }
        try {
            val bitmap = imageProxy.toBitmap()
            val rotation = imageProxy.imageInfo.rotationDegrees
            val matrix = Matrix().apply {
                postRotate(rotation.toFloat())
                // Preview frontal é espelhado: espelhamos a imagem analisada para os pontos coincidirem.
                if (mirror) postScale(-1f, 1f, bitmap.width / 2f, bitmap.height / 2f)
            }
            val oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            val ts = maxOf(SystemClock.uptimeMillis(), lastTimestamp + 1)
            lastTimestamp = ts
            lm.detectAsync(BitmapImageBuilder(oriented).build(), ts)
        } catch (e: Exception) {
            Log.w(TAG, "Quadro ignorado: ${e.message}")
        } finally {
            imageProxy.close()
        }
    }

    fun close() {
        closed = true
        val lm = landmarker
        landmarker = null
        try {
            lm?.close()
        } catch (ignored: Exception) {
        }
    }

    private fun onResult(result: PoseLandmarkerResult, input: MPImage) {
        val ts = result.timestampMs()
        val poses = result.landmarks()
        if (poses.isEmpty() || poses[0].size < Lm.COUNT) {
            onFrame(null, ts)
            return
        }
        val lms = poses[0]
        val x = FloatArray(Lm.COUNT)
        val y = FloatArray(Lm.COUNT)
        val z = FloatArray(Lm.COUNT)
        val vis = FloatArray(Lm.COUNT)
        for (i in 0 until Lm.COUNT) {
            val l = lms[i]
            x[i] = l.x()
            y[i] = l.y()
            z[i] = l.z()
            vis[i] = l.visibility().orElse(0f)
        }
        var wx: FloatArray? = null
        var wy: FloatArray? = null
        var wz: FloatArray? = null
        val world = result.worldLandmarks().firstOrNull()
        if (world != null && world.size >= Lm.COUNT) {
            wx = FloatArray(Lm.COUNT)
            wy = FloatArray(Lm.COUNT)
            wz = FloatArray(Lm.COUNT)
            for (i in 0 until Lm.COUNT) {
                wx[i] = world[i].x()
                wy[i] = world[i].y()
                wz[i] = world[i].z()
            }
        }
        val aspect = input.width.toFloat() / input.height.toFloat()
        onFrame(PoseFrame(x, y, z, vis, wx, wy, wz, aspect, ts), ts)
    }

    private fun onError(error: RuntimeException) {
        Log.e(TAG, "Erro do Pose Landmarker", error)
        onProblem(CameraProblem.MODEL_MISSING)
    }

    private companion object {
        const val TAG = "PoseLandmarkerHelper"
    }
}
