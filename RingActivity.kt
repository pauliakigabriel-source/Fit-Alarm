package com.fitalarm.app.ui.ring

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.fitalarm.app.alarm.RingState
import com.fitalarm.app.domain.Challenge
import com.fitalarm.app.domain.ChallengeStep
import com.fitalarm.app.domain.Exercise
import com.fitalarm.app.ui.theme.FitAlarmTheme

/**
 * Tela do alarme: aparece sobre a tela de bloqueio, mantém a tela ligada e não tem botão de desligar.
 * Também hospeda o "treino de teste" (EXTRA_PRACTICE_SPEC), que reaproveita todo o fluxo sem tocar alarme.
 */
class RingActivity : ComponentActivity() {
    private val alarmId: Int by lazy { intent.getIntExtra(EXTRA_ALARM_ID, -1) }
    private val practiceSpec: String? by lazy { intent.getStringExtra(EXTRA_PRACTICE_SPEC) }

    private val vm: WorkoutViewModel by viewModels { WorkoutViewModel.Factory(application, alarmId, practiceSpec) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        showOverLockScreen()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            FitAlarmTheme {
                RingRoot(vm = vm, onClose = { finishAndRemoveTask() })
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Um alarme real tem prioridade sobre o treino de teste.
        if (practiceSpec != null && intent.hasExtra(EXTRA_ALARM_ID)) {
            finish()
            startActivity(intent)
        }
    }

    override fun onStart() {
        super.onStart()
        if (practiceSpec == null) RingState.activityVisible = true
    }

    override fun onStop() {
        if (practiceSpec == null) RingState.activityVisible = false
        super.onStop()
    }

    companion object {
        const val EXTRA_ALARM_ID = "alarm_id"
        const val EXTRA_PRACTICE_SPEC = "practice_spec"

        fun startPractice(context: Context, exercise: Exercise) {
            val step = ChallengeStep(exercise, if (exercise.isHold) 10 else 3)
            context.startActivity(
                Intent(context, RingActivity::class.java)
                    .putExtra(EXTRA_PRACTICE_SPEC, Challenge.encode(listOf(step)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
