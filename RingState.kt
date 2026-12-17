package com.fitalarm.app.alarm

import kotlinx.coroutines.flow.MutableStateFlow

/** Estado em memória compartilhado entre o serviço do alarme e a tela de exercícios (mesmo processo). */
object RingState {
    val activeAlarmId = MutableStateFlow<Int?>(null)

    @Volatile
    var activityVisible: Boolean = false
}
