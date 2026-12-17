package com.fitalarm.app.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.fitalarm.app.R
import com.fitalarm.app.domain.AlarmIntensity
import com.fitalarm.app.domain.ToneCatalog
import kotlin.math.roundToInt

/** Toca o alarme no stream de ALARME (ignora o volume de mídia), com rampa de volume e vibração. */
class AlarmSoundPlayer(private val context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var focusRequest: AudioFocusRequest? = null
    private var previousStreamVolume: Int? = null
    private var ramp: Runnable? = null

    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun start(toneSpec: String, intensity: AlarmIntensity, vibrate: Boolean, adjustSystemVolume: Boolean = true) {
        stop()
        requestFocus()
        if (adjustSystemVolume) applyStreamVolume(intensity)
        val mp = createPlayer(toneSpec)
        player = mp
        if (mp != null) {
            val ramping = adjustSystemVolume && intensity.rampSeconds > 0
            val startVolume = if (ramping) 0.25f else 1f
            mp.setVolume(startVolume, startVolume)
            try {
                mp.start()
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Falha ao iniciar o áudio", e)
            }
            if (ramping) startRamp(mp, intensity.rampSeconds)
        }
        if (vibrate) startVibration()
    }

    fun stop() {
        ramp?.let { handler.removeCallbacks(it) }
        ramp = null
        player?.let {
            try { it.stop() } catch (ignored: Exception) { }
            try { it.release() } catch (ignored: Exception) { }
        }
        player = null
        try { vibrator?.cancel() } catch (ignored: Exception) { }
        vibrator = null
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
        previousStreamVolume?.let {
            try { audioManager.setStreamVolume(AudioManager.STREAM_ALARM, it, 0) } catch (ignored: Exception) { }
        }
        previousStreamVolume = null
    }

    private fun requestFocus() {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { }
            .build()
        focusRequest = request
        audioManager.requestAudioFocus(request)
    }

    private fun applyStreamVolume(intensity: AlarmIntensity) {
        try {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            previousStreamVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            val target = (max * intensity.volume).roundToInt().coerceIn(1, max)
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
        } catch (e: Exception) {
            Log.w(TAG, "Não foi possível ajustar o volume do alarme", e)
        }
    }

    private fun createPlayer(spec: String): MediaPlayer? {
        val candidates = listOfNotNull(
            resolveUri(spec),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
        )
        for (uri in candidates) {
            val mp = MediaPlayer()
            try {
                mp.setAudioAttributes(attrs)
                mp.setDataSource(context, uri)
                mp.isLooping = true
                mp.prepare()
                return mp
            } catch (e: Exception) {
                Log.w(TAG, "Falha ao carregar $uri", e)
                try { mp.release() } catch (ignored: Exception) { }
            }
        }
        return null
    }

    private fun resolveUri(spec: String): Uri? = when {
        spec == ToneCatalog.CLASSIC -> rawUri(R.raw.tone_classic)
        spec == ToneCatalog.SIREN -> rawUri(R.raw.tone_siren)
        spec == ToneCatalog.PULSE -> rawUri(R.raw.tone_pulse)
        spec == ToneCatalog.SYSTEM -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        spec.startsWith(ToneCatalog.URI_PREFIX) -> runCatching { Uri.parse(spec.removePrefix(ToneCatalog.URI_PREFIX)) }.getOrNull()
        else -> rawUri(R.raw.tone_classic)
    }

    private fun rawUri(resId: Int): Uri = Uri.parse("android.resource://${context.packageName}/$resId")

    private fun startRamp(mp: MediaPlayer, seconds: Int) {
        val totalSteps = seconds * 2
        var step = 0
        val runnable = object : Runnable {
            override fun run() {
                step++
                val v = (0.25f + 0.75f * step / totalSteps).coerceAtMost(1f)
                try { mp.setVolume(v, v) } catch (ignored: Exception) { return }
                if (step < totalSteps) handler.postDelayed(this, 500L)
            }
        }
        ramp = runnable
        handler.postDelayed(runnable, 500L)
    }

    @Suppress("DEPRECATION")
    private fun startVibration() {
        val v: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (v == null || !v.hasVibrator()) return
        vibrator = v
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 700, 400), 0)
        try {
            v.vibrate(effect, attrs)
        } catch (e: Exception) {
            try { v.vibrate(effect) } catch (ignored: Exception) { }
        }
    }

    private companion object {
        const val TAG = "AlarmSoundPlayer"
    }
}
