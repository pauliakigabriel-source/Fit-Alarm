package com.fitalarm.app.ui.ring

import android.content.Context
import android.hardware.display.DisplayManager
import android.util.Size
import android.view.Surface
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitalarm.app.pose.CameraProblem
import com.fitalarm.app.pose.PoseFrame
import com.fitalarm.app.pose.PoseLandmarkerHelper
import com.fitalarm.app.ui.theme.Fit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.max

/**
 * Câmera frontal (CameraX) + análise de pose em tempo real (MediaPipe), tudo local.
 * Prévia e análise usam a mesma proporção 4:3, então o esqueleto cai exatamente sobre o corpo.
 */
@Composable
fun CameraPoseView(
    modifier: Modifier,
    onFrame: (PoseFrame?, Long) -> Unit,
    onStarted: () -> Unit,
    onProblem: (CameraProblem) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnFrame by rememberUpdatedState(onFrame)
    val currentOnStarted by rememberUpdatedState(onStarted)
    val currentOnProblem by rememberUpdatedState(onProblem)

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val helper = remember {
        PoseLandmarkerHelper(
            context.applicationContext,
            onFrame = { frame, ts -> currentOnFrame(frame, ts) },
            onProblem = { problem -> currentOnProblem(problem) },
        )
    }

    // Carrega o modelo fora da thread principal.
    LaunchedEffect(helper) { withContext(Dispatchers.Default) { helper.setup() } }
    DisposableEffect(helper) { onDispose { helper.close() } }

    DisposableEffect(lifecycleOwner, previewView) {
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        var provider: ProcessCameraProvider? = null
        var analysis: ImageAnalysis? = null

        // O app gira com o aparelho: mantém a análise alinhada com a rotação da tela.
        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {}
            override fun onDisplayRemoved(displayId: Int) {}
            override fun onDisplayChanged(displayId: Int) {
                val rotation = previewView.display?.rotation ?: return
                analysis?.targetRotation = rotation
            }
        }
        displayManager.registerDisplayListener(displayListener, null)

        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val p = future.get()
                provider = p
                val hasFront = p.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                val selector = when {
                    hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                    p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                    else -> {
                        currentOnProblem(CameraProblem.NO_CAMERA)
                        return@addListener
                    }
                }
                val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
                val ratio = AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO)

                val preview = Preview.Builder()
                    .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(ratio).build())
                    .setTargetRotation(rotation)
                    .build()
                preview.surfaceProvider = previewView.surfaceProvider

                val analysisUseCase = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setAspectRatioStrategy(ratio)
                            .setResolutionStrategy(
                                ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                            )
                            .build(),
                    )
                    .setTargetRotation(rotation)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                analysisUseCase.setAnalyzer(analysisExecutor) { proxy -> helper.detect(proxy, mirror = hasFront) }
                analysis = analysisUseCase

                p.unbindAll()
                p.bindToLifecycle(lifecycleOwner, selector, preview, analysisUseCase)
                currentOnStarted()
            } catch (t: Throwable) {
                currentOnProblem(CameraProblem.CAMERA_ERROR)
            }
        }, mainExecutor)

        onDispose {
            displayManager.unregisterDisplayListener(displayListener)
            analysis?.clearAnalyzer()
            provider?.unbindAll()
            analysisExecutor.shutdown()
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}

private val BONES = intArrayOf(
    11, 12, 11, 23, 12, 24, 23, 24,
    11, 13, 13, 15, 12, 14, 14, 16,
    23, 25, 25, 27, 24, 26, 26, 28,
    27, 31, 28, 32, 27, 29, 28, 30,
)
private val JOINTS = intArrayOf(0, 11, 12, 13, 14, 15, 16, 23, 24, 25, 26, 27, 28)

/** Esqueleto em neon sobre a câmera. Verde = forma correta; âmbar = corrigir a postura. */
@Composable
fun PoseOverlay(overlay: StateFlow<OverlayState>, modifier: Modifier = Modifier) {
    val state by overlay.collectAsStateWithLifecycle()
    Canvas(modifier) { drawPose(state) }
}

private fun DrawScope.drawPose(state: OverlayState) {
    val f = state.frame ?: return
    val color = if (state.ok) Fit.Neon else Fit.Warn
    // A prévia usa FILL_CENTER: mesma conta de escala/recorte para os pontos coincidirem.
    val scale = max(size.width / f.aspect, size.height)
    val offX = (size.width - f.aspect * scale) / 2f
    val offY = (size.height - scale) / 2f
    fun pt(i: Int) = Offset(f.x[i] * f.aspect * scale + offX, f.y[i] * scale + offY)

    val line = 4.dp.toPx()
    var i = 0
    while (i < BONES.size) {
        val a = BONES[i]
        val b = BONES[i + 1]
        if (f.vis[a] >= 0.4f && f.vis[b] >= 0.4f) {
            drawLine(color.copy(alpha = 0.25f), pt(a), pt(b), strokeWidth = line * 2.6f, cap = StrokeCap.Round)
            drawLine(color, pt(a), pt(b), strokeWidth = line, cap = StrokeCap.Round)
        }
        i += 2
    }
    for (j in JOINTS) {
        if (f.vis[j] >= 0.4f) drawCircle(color, radius = line * 1.2f, center = pt(j))
    }
}
